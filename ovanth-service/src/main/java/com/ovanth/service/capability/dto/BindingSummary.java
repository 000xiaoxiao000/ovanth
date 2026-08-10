package com.ovanth.service.capability.dto;

import java.time.OffsetDateTime;

/**
 * 绑定列表项（设计 §8.2）。
 */
public record BindingSummary(
        long id,
        String applicationId,
        String intent,
        String skillKey,
        boolean enabled,
        int priority,
        String bindConfig,
        OffsetDateTime createdAt) {
}
