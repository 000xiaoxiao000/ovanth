package com.ovanth.service.capability.dto;

import com.ovanth.service.capability.domain.CapabilityKind;

import java.time.OffsetDateTime;

/**
 * 能力列表项（设计 §8.2 约定：Summary 不含 instruction/tool_policy 等大字段）。
 */
public record CapabilitySummary(
        String skillKey,
        String skillName,
        CapabilityKind skillType,
        String description,
        boolean enabled,
        String currentVersion,
        OffsetDateTime publishedAt,
        int versionCount) {
}
