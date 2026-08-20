package com.ovanth.service.platform.dto;

import java.util.List;

/**
 * 平台配置响应（设计 §8.1）：model + toolGateway 只读配置，API key 永不返回。
 */
public record ConfigResponse(ModelConfig model, ToolGatewayConfig toolGateway, List<ConnectorInfo> connectors) {

    public record ModelConfig(
            String baseUrl,
            String model,
            int maxTokens,
            double temperature,
            int timeoutSeconds,
            boolean apiKeyConfigured) {
    }

    public record ToolGatewayConfig(
            String baseUrl,
            boolean discoverable,
            List<?> tools) {
    }

    /** 连接器摘要：不在响应里返回任何 secret，只暴露元数据。 */
    public record ConnectorInfo(
            String connectorId,
            String type,
            String displayName,
            boolean enabled,
            String updatedAt) {
    }
}
