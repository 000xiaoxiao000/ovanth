package com.ovanth.service.capability.service;

import com.ovanth.service.capability.domain.Capability;
import com.ovanth.service.capability.domain.CapabilityVersion;
import com.ovanth.service.capability.domain.VersionSource;
import com.ovanth.service.capability.domain.VersionStatus;
import com.ovanth.service.capability.domain.exception.CapabilityNotFoundException;
import com.ovanth.service.capability.domain.exception.VersionNotFoundException;
import com.ovanth.service.capability.dto.CapabilityUpsertRequest;
import com.ovanth.service.capability.dto.CapabilityVersionUpsertRequest;
import com.ovanth.service.capability.repository.CapabilityRepository;
import com.ovanth.service.capability.repository.CapabilityVersionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Comparator;
import java.util.Optional;

/**
 * 能力写服务（设计 §9.1 / §10.1）。事务边界全部在此层；发布 = 2 条 UPDATE（结构性消除 P5）。
 */
@Service
public class CapabilityCommandService {

    private final CapabilityRepository capabilityRepository;
    private final CapabilityVersionRepository versionRepository;
    private final CapabilityValidator validator;
    private final CapabilityCatalogService catalogService;

    public CapabilityCommandService(CapabilityRepository capabilityRepository,
                                    CapabilityVersionRepository versionRepository,
                                    CapabilityValidator validator,
                                    CapabilityCatalogService catalogService) {
        this.capabilityRepository = capabilityRepository;
        this.versionRepository = versionRepository;
        this.validator = validator;
        this.catalogService = catalogService;
    }

    /** 创建能力主档；已存在则更新元信息（不触碰版本）。 */
    @Transactional
    public void createOrUpdate(String tenantId, CapabilityUpsertRequest req) {
        validator.validateMeta(req);
        String skillKey = req.skillKey().trim();
        Optional<Capability> existing = capabilityRepository.findByKey(tenantId, skillKey);
        Capability meta = new Capability(
                existing.map(Capability::id).orElse(null),
                tenantId,
                skillKey,
                req.skillName().trim(),
                req.skillType(),
                trimToNull(req.description()),
                req.enabled(),
                existing.map(Capability::currentVersionId).orElse(null),
                null,
                null);
        if (existing.isPresent()) {
            capabilityRepository.updateMeta(tenantId, meta);
        } else {
            capabilityRepository.insert(tenantId, meta);
        }
    }

    /** 保存版本；控制台保存同一版本时允许更新内容，发布状态由 publish 参数决定。 */
    @Transactional
    public void saveVersion(String tenantId, String skillKey, CapabilityVersionUpsertRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("version request is required");
        }
        if (!StringUtils.hasText(req.version())) {
            throw new IllegalArgumentException("version is required");
        }
        Capability capability = catalogService.findByKeyOrThrow(tenantId, skillKey);
        String version = req.version().trim();
        CapabilityVersion draft = new CapabilityVersion(
                null,
                tenantId,
                capability.id(),
                version,
                VersionStatus.DRAFT,
                trimToNull(req.instruction()),
                trimToNull(req.toolPolicy()),
                trimToNull(req.flowConfig()),
                trimToNull(req.changeNote()),
                req.sourceType() == null ? VersionSource.MANUAL : req.sourceType(),
                trimToNull(req.sourceFileId()),
                trimToNull(req.sourceDigest()),
                null,
                null,
                null);
        validator.validateVersion(capability.skillType(), draft);

        Optional<CapabilityVersion> existing = versionRepository.findBySkillAndVersion(capability.id(), version);
        if (existing.isPresent()) {
            CapabilityVersion current = existing.get();
            versionRepository.updateContent(new CapabilityVersion(
                    current.id(),
                    draft.tenantId(),
                    draft.skillId(),
                    draft.version(),
                    current.status(),
                    draft.instruction(),
                    draft.toolPolicy(),
                    draft.flowConfig(),
                    draft.changeNote(),
                    draft.sourceType(),
                    draft.sourceFileId(),
                    draft.sourceDigest(),
                    current.createdAt(),
                    current.updatedAt(),
                    current.publishedAt()));
        } else {
            versionRepository.insert(draft);
        }
        if (req.publish()) {
            publish(tenantId, skillKey, version);
        }
    }

    /** 发布版本：UPDATE status/published_at + UPDATE current_version_id，2 条 UPDATE 无中间态。 */
    @Transactional
    public void publish(String tenantId, String skillKey, String version) {
        if (!StringUtils.hasText(version)) {
            throw new IllegalArgumentException("version is required");
        }
        Capability capability = catalogService.findByKeyOrThrow(tenantId, skillKey);
        CapabilityVersion target = versionRepository.findBySkillAndVersion(capability.id(), version.trim())
                .orElseThrow(() -> new VersionNotFoundException(skillKey, version.trim()));
        if (target.status() == VersionStatus.ARCHIVED) {
            throw new IllegalArgumentException("archived version cannot be published: " + skillKey + "@" + version.trim());
        }
        versionRepository.updateStatus(target.id(), VersionStatus.PUBLISHED);
        capabilityRepository.updateCurrentVersion(tenantId, skillKey, target.id());
    }

    /**
     * 归档版本（设计 §9.1）。若归档的是 current，自动切到 published_at 最新的其他 PUBLISHED 版本；
     * 无其他 PUBLISHED 版本则 current_version_id 置 NULL。
     */
    @Transactional
    public void archive(String tenantId, String skillKey, String version) {
        if (!StringUtils.hasText(version)) {
            throw new IllegalArgumentException("version is required");
        }
        Capability capability = catalogService.findByKeyOrThrow(tenantId, skillKey);
        CapabilityVersion target = versionRepository.findBySkillAndVersion(capability.id(), version.trim())
                .orElseThrow(() -> new VersionNotFoundException(skillKey, version.trim()));
        if (target.status() == VersionStatus.ARCHIVED) {
            return;
        }
        if (capability.currentVersionId() != null && capability.currentVersionId().equals(target.id())) {
            CapabilityVersion replacement = versionRepository.listBySkill(capability.id()).stream()
                    .filter(v -> !v.id().equals(target.id()) && v.status() == VersionStatus.PUBLISHED)
                    .sorted(Comparator.comparing(CapabilityVersion::publishedAt,
                                    Comparator.nullsLast(Comparator.reverseOrder()))
                            .thenComparing(CapabilityVersion::id, Comparator.reverseOrder()))
                    .findFirst()
                    .orElse(null);
            capabilityRepository.updateCurrentVersion(tenantId, skillKey, replacement == null ? null : replacement.id());
        }
        versionRepository.updateStatus(target.id(), VersionStatus.ARCHIVED);
    }

    /** 能力级启停（设计 §4.2.1 / P11：enabled 是能力级开关，不再混用版本级语义）。 */
    @Transactional
    public void setEnabled(String tenantId, String skillKey, boolean enabled) {
        Capability capability = catalogService.findByKeyOrThrow(tenantId, skillKey);
        capabilityRepository.updateMeta(tenantId, new Capability(
                capability.id(),
                capability.tenantId(),
                capability.skillKey(),
                capability.skillName(),
                capability.skillType(),
                capability.description(),
                enabled,
                capability.currentVersionId(),
                capability.createdAt(),
                capability.updatedAt()));
    }

    /** 删除能力；版本由 FK CASCADE 清理，绑定保留（弱引用，便于排查）。 */
    @Transactional
    public void delete(String tenantId, String skillKey) {
        catalogService.findByKeyOrThrow(tenantId, skillKey);
        capabilityRepository.deleteByKey(tenantId, skillKey);
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
