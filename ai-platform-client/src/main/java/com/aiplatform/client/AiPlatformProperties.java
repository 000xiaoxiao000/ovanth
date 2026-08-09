package com.aiplatform.client;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ai-platform connection configuration. Caller applications configure it in application.yml:
 * <pre>
 * ai-platform:
 *   base-url: http://localhost:8898
 * </pre>
 */
@ConfigurationProperties(prefix = "ai-platform")
public class AiPlatformProperties {

    private String baseUrl = "http://localhost:8898";
    private int connectTimeoutMs = 2000;
    private int readTimeoutMs = 120000;
    private String tenantId = "default";
    private String userId;
    /** Optional tool gateway token configured by the caller application. */
    private String toolToken;

    public String getToolToken() {
        return toolToken;
    }

    public void setToolToken(String toolToken) {
        this.toolToken = toolToken;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(int connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }
}
