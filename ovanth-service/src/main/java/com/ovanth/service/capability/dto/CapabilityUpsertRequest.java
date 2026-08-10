package com.ovanth.service.capability.dto;

import com.ovanth.service.capability.domain.CapabilityKind;

/**
 * 能力主档创建/更新请求（设计 §8.2）。
 */
public record CapabilityUpsertRequest(
        String skillKey,
        String skillName,
        CapabilityKind skillType,
        String description,
        boolean enabled) {
}
