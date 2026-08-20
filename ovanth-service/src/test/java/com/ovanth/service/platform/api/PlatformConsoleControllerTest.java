package com.ovanth.service.platform.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ovanth.service.config.PlatformProperties;
import com.ovanth.service.config.ToolGatewayProperties;
import com.ovanth.service.connector.service.ConnectorConfigService;
import com.ovanth.service.platform.dto.ConfigResponse;
import com.ovanth.service.service.ModelProviderService;
import com.ovanth.service.tool.ToolGatewayClient;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlatformConsoleControllerTest {

    private final PlatformProperties platformProperties = new PlatformProperties();
    private final ToolGatewayProperties toolGatewayProperties = new ToolGatewayProperties();
    private final ToolGatewayClient toolGatewayClient = mock(ToolGatewayClient.class);
    private final ConnectorConfigService connectorConfigService = mock(ConnectorConfigService.class);
    private final ModelProviderService modelProviderService = mock(ModelProviderService.class);

    @Test
    void configReflectsResolvedProviderApiKey() {
        PlatformConsoleController controller = new PlatformConsoleController(
                platformProperties,
                toolGatewayProperties,
                toolGatewayClient,
                connectorConfigService,
                modelProviderService);
        when(modelProviderService.resolve()).thenReturn(
                new ModelProviderService.ResolvedProvider(
                        "https://api.example.com/v1",
                        "example-model",
                        "stored-key",
                        2048,
                        0.7,
                        90));
        when(toolGatewayClient.listTools()).thenReturn(new ObjectMapper().createArrayNode());
        when(connectorConfigService.listAll()).thenReturn(List.of());

        ConfigResponse response = controller.config();

        assertThat(response.model().baseUrl()).isEqualTo("https://api.example.com/v1");
        assertThat(response.model().model()).isEqualTo("example-model");
        assertThat(response.model().apiKeyConfigured()).isTrue();
    }

    @Test
    void healthReflectsResolvedProviderApiKey() {
        platformProperties.setConsoleToken("console-token");
        PlatformConsoleController controller = new PlatformConsoleController(
                platformProperties,
                toolGatewayProperties,
                toolGatewayClient,
                connectorConfigService,
                modelProviderService);
        when(modelProviderService.resolve()).thenReturn(
                new ModelProviderService.ResolvedProvider(
                        "https://api.example.com/v1",
                        "example-model",
                        null,
                        2048,
                        0.7,
                        90));

        assertThat(controller.health().apiKeyConfigured()).isFalse();
        assertThat(controller.health().consoleTokenEnabled()).isTrue();
    }
}
