package com.aiplatform.service.skill;

import java.time.OffsetDateTime;

public record SkillBinding(
        Long id,
        String tenantId,
        String applicationId,
        String intent,
        String skillKey,
        boolean enabled,
        boolean defaultBinding,
        String bindConfig,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {
}
