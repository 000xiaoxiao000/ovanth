package com.ovanth.service.capability.dto;

/**
 * 绑定保存请求（设计 §8.2 / §4.2.3）。intent 为空串表示通配全部意图；
 * applicationId 为 '*' 表示租户级兜底。
 */
public record BindingUpsertRequest(
        String applicationId,
        String intent,
        String skillKey,
        boolean enabled,
        int priority,
        String bindConfig) {
}
