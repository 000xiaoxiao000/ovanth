package com.aiplatform.service.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.aiplatform.service.config.ToolGatewayProperties;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Component
public class ToolGatewayClient {

    public static final String TOOL_TOKEN_HEADER = "X-AI-TOOL-TOKEN";

    private final RestClient restClient;

    public ToolGatewayClient(ToolGatewayProperties properties) {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(createRequestFactory(properties));
        if (StringUtils.hasText(properties.getToolToken())) {
            builder.defaultHeader(TOOL_TOKEN_HEADER, properties.getToolToken());
        }
        this.restClient = builder.build();
    }

    private SimpleClientHttpRequestFactory createRequestFactory(ToolGatewayProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.getConnectTimeoutMs());
        factory.setReadTimeout(properties.getReadTimeoutMs());
        return factory;
    }

    public JsonNode call(String method, String path, Object body) {
        String normalizedMethod = StringUtils.hasText(method) ? method.trim().toUpperCase() : "POST";
        String normalizedPath = normalizePath(path);
        HttpMethod httpMethod = HttpMethod.valueOf(normalizedMethod);
        RestClient.RequestBodySpec spec = restClient.method(httpMethod)
                .uri(normalizedPath)
                .contentType(MediaType.APPLICATION_JSON);
        if (body == null || httpMethod == HttpMethod.GET || httpMethod == HttpMethod.DELETE) {
            return spec.retrieve().body(JsonNode.class);
        }
        return spec.body(body).retrieve().body(JsonNode.class);
    }

    /** 拉取外部工具网关清单。网关不可达时返回 null，避免影响平台自身启动和管理页。 */
    public JsonNode listTools() {
        try {
            return restClient.get()
                    .uri("/tools")
                    .retrieve()
                    .body(JsonNode.class);
        } catch (Exception e) {
            return null;
        }
    }

    public JsonNode call(Map<String, Object> request) {
        String method = text(request.getOrDefault("method", "POST"));
        String path = text(request.get("path"));
        Object body = request.get("body");
        return call(method, path, body);
    }

    private String normalizePath(String path) {
        if (!StringUtils.hasText(path)) {
            throw new IllegalArgumentException("tool gateway path is required");
        }
        String value = path.trim();
        if (value.startsWith("http://") || value.startsWith("https://")) {
            throw new IllegalArgumentException("tool gateway path must be relative");
        }
        return value.startsWith("/") ? value : "/" + value;
    }

    private String text(Object value) {
        if (value == null || value instanceof JsonNode node && node.isNull()) {
            return "";
        }
        if (value instanceof JsonNode node) {
            return node.asText("");
        }
        return String.valueOf(value);
    }
}
