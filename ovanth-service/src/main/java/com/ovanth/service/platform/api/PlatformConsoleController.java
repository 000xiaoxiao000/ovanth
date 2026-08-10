package com.ovanth.service.platform.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.ovanth.service.config.AiProperties;
import com.ovanth.service.config.PlatformProperties;
import com.ovanth.service.config.ToolGatewayProperties;
import com.ovanth.service.platform.dto.ConfigResponse;
import com.ovanth.service.platform.dto.HealthResponse;
import com.ovanth.service.tool.ToolGatewayClient;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 平台配置/健康 API（设计 §8.1，拆自 AiConsoleController，依赖 4）。
 */
@RestController
public class PlatformConsoleController {

    private final AiProperties aiProperties;
    private final PlatformProperties platformProperties;
    private final ToolGatewayProperties toolGatewayProperties;
    private final ToolGatewayClient toolGatewayClient;

    public PlatformConsoleController(AiProperties aiProperties,
                                     PlatformProperties platformProperties,
                                     ToolGatewayProperties toolGatewayProperties,
                                     ToolGatewayClient toolGatewayClient) {
        this.aiProperties = aiProperties;
        this.platformProperties = platformProperties;
        this.toolGatewayProperties = toolGatewayProperties;
        this.toolGatewayClient = toolGatewayClient;
    }

    @GetMapping("/api/console/config")
    public ConfigResponse config() {
        ConfigResponse.ModelConfig model = new ConfigResponse.ModelConfig(
                aiProperties.getBaseUrl(),
                aiProperties.getModel(),
                aiProperties.getMaxTokens() == null ? 0 : aiProperties.getMaxTokens(),
                aiProperties.getTemperature() == null ? 0 : aiProperties.getTemperature(),
                aiProperties.getTimeoutSeconds() == null ? 0 : aiProperties.getTimeoutSeconds(),
                StringUtils.hasText(aiProperties.getApiKey()));
        JsonNode toolList = toolGatewayClient.listTools();
        ConfigResponse.ToolGatewayConfig tools = new ConfigResponse.ToolGatewayConfig(
                toolGatewayProperties.getBaseUrl(),
                true,
                toolList == null ? List.of() : List.of(toolList));
        return new ConfigResponse(model, tools);
    }

    @GetMapping("/health")
    public HealthResponse health() {
        return new HealthResponse(
                "UP",
                StringUtils.hasText(aiProperties.getApiKey()),
                StringUtils.hasText(platformProperties.getConsoleToken()));
    }
}
