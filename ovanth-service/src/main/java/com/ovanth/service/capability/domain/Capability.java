package com.ovanth.service.capability.domain;

import java.time.OffsetDateTime;

/**
 * 能力主档（设计 §4.2.1 / §10.1）。{@code tenant + skill_key} 唯一，每能力一行。
 * {@code currentVersionId} 是当前生效版本指针（弱引用，无外键），NULL = 尚无已发布版本。
 */
public record Capability(
        Long id,
        String tenantId,
        String skillKey,
        String skillName,
        CapabilityKind skillType,
        String description,
        boolean enabled,
        Long currentVersionId,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {
}
