package com.ovanth.service.connector.dto;

/**
 * 控制台 / 列表 API 用 — 不暴露 secret。
 */
public record ConnectorSummary(
        String connectorId,
        String connectorType,
        String displayName,
        boolean enabled,
        String description,
        String configJson,   // 非敏感配置明文返回
        boolean hasSecret,   // 是否已配置凭证（不回传值）
        String updatedAt) {
}
