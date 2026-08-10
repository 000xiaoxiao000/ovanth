package com.ovanth.service.capability.service;

import com.ovanth.service.capability.domain.Capability;
import com.ovanth.service.capability.domain.CapabilityBinding;
import com.ovanth.service.capability.domain.CapabilityVersion;
import com.ovanth.service.capability.domain.ResolvedCapability;
import com.ovanth.service.capability.domain.VersionStatus;
import com.ovanth.service.capability.domain.exception.CapabilityDisabledException;
import com.ovanth.service.capability.domain.exception.CapabilityNotFoundException;
import com.ovanth.service.capability.domain.exception.CapabilityNotPublishedException;
import com.ovanth.service.capability.domain.exception.VersionNotFoundException;
import com.ovanth.service.capability.repository.CapabilityBindingRepository;
import com.ovanth.service.capability.repository.CapabilityRepository;
import com.ovanth.service.capability.repository.CapabilityVersionRepository;
import com.ovanth.service.model.AiTaskRequest;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 四级优先级解析链（设计 §7.1，修复 P2）。
 *
 * <pre>
 * ① skillKey 显式指定 → 查主档 → enabled=false → CapabilityDisabledException
 *    → skillVersion 指定 ? 查该版本(非 ARCHIVED) : 取 current_version_id
 *    → 返回 ResolvedCapability(capability, version, binding=null)
 * ② 未指定 → 走绑定链 L1(app,intent) L2(app,'') L3('*',intent) L4('*','')
 * ③ 命中绑定 → 用 binding.skill_key 复用 ① 流程
 * ④ 全部未命中 → null（AgentRunner 保持裸 prompt，不报错）
 * </pre>
 */
@Service
public class CapabilityResolveService {

    private final CapabilityRepository capabilityRepository;
    private final CapabilityVersionRepository versionRepository;
    private final CapabilityBindingRepository bindingRepository;

    public CapabilityResolveService(CapabilityRepository capabilityRepository,
                                    CapabilityVersionRepository versionRepository,
                                    CapabilityBindingRepository bindingRepository) {
        this.capabilityRepository = capabilityRepository;
        this.versionRepository = versionRepository;
        this.bindingRepository = bindingRepository;
    }

    public ResolvedCapability resolve(String tenantId, AiTaskRequest request) {
        if (request == null) {
            return null;
        }
        String explicitSkillKey = trimToNull(request.getSkillKey());
        if (StringUtils.hasText(explicitSkillKey)) {
            Capability capability = requireCapability(tenantId, explicitSkillKey);
            CapabilityVersion version = resolveVersion(tenantId, capability, trimToNull(request.getSkillVersion()));
            return new ResolvedCapability(capability, version, null);
        }
        CapabilityBinding binding = bindingRepository.resolveBest(tenantId, request.getApplicationId(), request.getIntent())
                .orElse(null);
        if (binding == null) {
            return null;
        }
        Capability capability = requireCapability(tenantId, binding.skillKey());
        CapabilityVersion version = resolveVersion(tenantId, capability, trimToNull(request.getSkillVersion()));
        return new ResolvedCapability(capability, version, binding);
    }

    private Capability requireCapability(String tenantId, String skillKey) {
        Capability capability = capabilityRepository.findByKey(tenantId, skillKey)
                .orElseThrow(() -> new CapabilityNotFoundException("capability not found: " + skillKey));
        if (!capability.enabled()) {
            throw new CapabilityDisabledException(skillKey);
        }
        return capability;
    }

    private CapabilityVersion resolveVersion(String tenantId, Capability capability, String requestedVersion) {
        CapabilityVersion version;
        if (StringUtils.hasText(requestedVersion)) {
            version = versionRepository.findBySkillAndVersion(capability.id(), requestedVersion)
                    .orElseThrow(() -> new VersionNotFoundException(capability.skillKey(), requestedVersion));
            if (version.status() == VersionStatus.ARCHIVED) {
                throw new VersionNotFoundException(capability.skillKey(), requestedVersion);
            }
            return version;
        }
        if (capability.currentVersionId() == null) {
            throw new CapabilityNotPublishedException(capability.skillKey());
        }
        version = versionRepository.findById(capability.currentVersionId())
                .orElseThrow(() -> new CapabilityNotPublishedException(capability.skillKey()));
        if (version.status() == VersionStatus.ARCHIVED) {
            throw new CapabilityNotPublishedException(capability.skillKey());
        }
        return version;
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
