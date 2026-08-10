package com.ovanth.service.capability.service;

import com.ovanth.service.capability.domain.CapabilityBinding;
import com.ovanth.service.capability.dto.BindingSummary;
import com.ovanth.service.capability.dto.BindingUpsertRequest;
import com.ovanth.service.capability.repository.CapabilityBindingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 能力绑定服务（设计 §10.1）。绑定可以先于能力创建（先声明路由后落能力），
 * resolve 时对不存在的 skill_key 报 CapabilityNotFoundException。
 */
@Service
public class CapabilityBindingService {

    private final CapabilityBindingRepository bindingRepository;

    public CapabilityBindingService(CapabilityBindingRepository bindingRepository) {
        this.bindingRepository = bindingRepository;
    }

    public List<BindingSummary> list(String tenantId, String applicationId) {
        return bindingRepository.list(tenantId, applicationId).stream()
                .map(this::toSummary)
                .toList();
    }

    /** upsert 单行（设计 §9.1）。intent 空串 = 通配全部意图；applicationId '*' = 租户兜底。 */
    @Transactional
    public void save(String tenantId, BindingUpsertRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("binding request is required");
        }
        if (!StringUtils.hasText(req.applicationId())) {
            throw new IllegalArgumentException("applicationId is required");
        }
        if (!StringUtils.hasText(req.skillKey())) {
            throw new IllegalArgumentException("skillKey is required");
        }
        bindingRepository.upsert(tenantId, new CapabilityBinding(
                null,
                tenantId,
                req.applicationId().trim(),
                StringUtils.hasText(req.intent()) ? req.intent().trim() : "",
                req.skillKey().trim(),
                req.enabled(),
                req.priority(),
                trimToNull(req.bindConfig()),
                null,
                null));
    }

    @Transactional
    public void delete(String tenantId, long id) {
        bindingRepository.delete(tenantId, id);
    }

    private BindingSummary toSummary(CapabilityBinding b) {
        return new BindingSummary(
                b.id(),
                b.applicationId(),
                b.intent(),
                b.skillKey(),
                b.enabled(),
                b.priority(),
                b.bindConfig(),
                b.createdAt());
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
