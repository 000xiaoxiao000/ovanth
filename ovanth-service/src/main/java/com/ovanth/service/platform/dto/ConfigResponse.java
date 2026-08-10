package com.ovanth.service.platform.dto;

import java.util.List;

/**
 * 平台配置响应（设计 §8.1）：model + toolGateway 只读配置，API key 永不返回。
 */
public record ConfigResponse(ModelConfig model, ToolGatewayConfig toolGateway) {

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
}
