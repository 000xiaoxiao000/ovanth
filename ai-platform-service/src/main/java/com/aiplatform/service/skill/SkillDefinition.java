package com.aiplatform.service.skill;

import java.time.OffsetDateTime;

public record SkillDefinition(
        Long id,
        String tenantId,
        String skillKey,
        String skillName,
        String skillType,
        String description,
        String instruction,
        String toolPolicy,
        boolean enabled,
        boolean defaultSkill,
        String version,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        OffsetDateTime publishedAt) {
}
