package com.ovanth.service.platform.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.ovanth.service.config.PlatformProperties;
import com.ovanth.service.config.ToolGatewayProperties;
import com.ovanth.service.service.ModelProviderService;
import com.ovanth.service.connector.service.ConnectorConfigService;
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

    private final PlatformProperties platformProperties;
    private final ToolGatewayProperties toolGatewayProperties;
    private final ToolGatewayClient toolGatewayClient;
    private final ConnectorConfigService connectorConfigService;
    private final ModelProviderService modelProviderService;

    public PlatformConsoleController(PlatformProperties platformProperties,
                                     ToolGatewayProperties toolGatewayProperties,
                                     ToolGatewayClient toolGatewayClient,
                                     ConnectorConfigService connectorConfigService,
                                     ModelProviderService modelProviderService) {
        this.platformProperties = platformProperties;
        this.toolGatewayProperties = toolGatewayProperties;
        this.toolGatewayClient = toolGatewayClient;
        this.connectorConfigService = connectorConfigService;
        this.modelProviderService = modelProviderService;
    }

    @GetMapping("/api/console/config")
    public ConfigResponse config() {
        ModelProviderService.ResolvedProvider resolvedProvider = modelProviderService.resolve();
        ConfigResponse.ModelConfig model = new ConfigResponse.ModelConfig(
                resolvedProvider.baseUrl(),
                resolvedProvider.model(),
                resolvedProvider.maxTokens(),
                resolvedProvider.temperature(),
                resolvedProvider.timeoutSeconds(),
                StringUtils.hasText(resolvedProvider.apiKey()));
        JsonNode toolList = toolGatewayClient.listTools();
        ConfigResponse.ToolGatewayConfig tools = new ConfigResponse.ToolGatewayConfig(
                toolGatewayProperties.getBaseUrl(),
                true,
                toolList == null ? List.of() : List.of(toolList));
        List<ConfigResponse.ConnectorInfo> connectors = connectorConfigService.listAll().stream()
                .map(s -> new ConfigResponse.ConnectorInfo(
                        s.connectorId(),
                        s.connectorType(),
                        s.displayName(),
                        s.enabled(),
                        s.updatedAt()))
                .toList();
        return new ConfigResponse(model, tools, connectors);
    }

    @GetMapping("/health")
    public HealthResponse health() {
        ModelProviderService.ResolvedProvider resolvedProvider = modelProviderService.resolve();
        return new HealthResponse(
                "UP",
                StringUtils.hasText(resolvedProvider.apiKey()),
                StringUtils.hasText(platformProperties.getConsoleToken()));
    }
}
