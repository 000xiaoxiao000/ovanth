package com.ovanth.service.capability.service;

import com.ovanth.service.capability.domain.Capability;
import com.ovanth.service.capability.domain.CapabilityVersion;
import com.ovanth.service.capability.domain.exception.CapabilityNotFoundException;
import com.ovanth.service.capability.dto.CapabilityDetail;
import com.ovanth.service.capability.dto.CapabilitySummary;
import com.ovanth.service.capability.dto.CapabilityVersionSummary;
import com.ovanth.service.capability.repository.CapabilityRepository;
import com.ovanth.service.capability.repository.CapabilityVersionRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 能力查询服务（设计 §10.1）。只读，无事务。
 */
@Service
public class CapabilityCatalogService {

    private final CapabilityRepository capabilityRepository;
    private final CapabilityVersionRepository versionRepository;

    public CapabilityCatalogService(CapabilityRepository capabilityRepository,
                                    CapabilityVersionRepository versionRepository) {
        this.capabilityRepository = capabilityRepository;
        this.versionRepository = versionRepository;
    }

    public List<CapabilitySummary> list(String tenantId) {
        return capabilityRepository.listByTenant(tenantId).stream()
                .map(this::toSummary)
                .toList();
    }

    public CapabilityDetail detail(String tenantId, String skillKey) {
        Capability capability = findByKeyOrThrow(tenantId, skillKey);
        List<CapabilityVersionRepository.VersionWithSourceFlag> versions =
                versionRepository.listBySkillWithSourceFlag(capability.id());
        CapabilityVersionSummary current = null;
        if (capability.currentVersionId() != null) {
            for (CapabilityVersionRepository.VersionWithSourceFlag item : versions) {
                if (item.version().id().equals(capability.currentVersionId())) {
                    current = toVersionSummary(item.version(), item.sourceFileMissing(), true);
                    break;
                }
            }
        }
        List<CapabilityVersionSummary> summaries = versions.stream()
                .map(item -> toVersionSummary(item.version(), item.sourceFileMissing(),
                        capability.currentVersionId() != null && capability.currentVersionId().equals(item.version().id())))
                .toList();
        return new CapabilityDetail(toSummary(capability), current, summaries);
    }

    public List<CapabilityVersionSummary> versions(String tenantId, String skillKey) {
        Capability capability = findByKeyOrThrow(tenantId, skillKey);
        return versionRepository.listBySkillWithSourceFlag(capability.id()).stream()
                .map(item -> toVersionSummary(item.version(), item.sourceFileMissing(),
                        capability.currentVersionId() != null && capability.currentVersionId().equals(item.version().id())))
                .toList();
    }

    public Capability findByKeyOrThrow(String tenantId, String skillKey) {
        return capabilityRepository.findByKey(tenantId, skillKey)
                .orElseThrow(() -> new CapabilityNotFoundException("capability not found: " + skillKey));
    }

    private CapabilitySummary toSummary(Capability c) {
        CapabilityVersion current = c.currentVersionId() == null
                ? null
                : versionRepository.findById(c.currentVersionId()).orElse(null);
        return new CapabilitySummary(
                c.skillKey(),
                c.skillName(),
                c.skillType(),
                c.description(),
                c.enabled(),
                current == null ? null : current.version(),
                current == null ? null : current.publishedAt(),
                versionRepository.listBySkill(c.id()).size());
    }

    private CapabilityVersionSummary toVersionSummary(CapabilityVersion v, boolean sourceFileMissing, boolean current) {
        return new CapabilityVersionSummary(
                v.version(),
                v.status(),
                current,
                v.instruction(),
                v.toolPolicy(),
                v.flowConfig(),
                v.sourceType(),
                v.sourceFileId(),
                sourceFileMissing,
                v.createdAt(),
                v.publishedAt());
    }
}
