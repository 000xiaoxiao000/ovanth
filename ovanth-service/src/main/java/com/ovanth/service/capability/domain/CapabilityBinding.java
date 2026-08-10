package com.ovanth.service.capability.domain;

import java.time.OffsetDateTime;

/**
 * 能力绑定（设计 §4.2.3 / §10.1）。{@code (application, intent) → skill_key} 路由规则。
 * {@code application_id = '*'} 通配全部应用（租户级兜底）；{@code intent = ''} 通配全部意图。
 * intent 为 NOT NULL DEFAULT ''（修复 P9 的 NULL 唯一性失效）。
 */
public record CapabilityBinding(
        Long id,
        String tenantId,
        String applicationId,
        String intent,
        String skillKey,
        boolean enabled,
        int priority,
        String bindConfig,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {
}
