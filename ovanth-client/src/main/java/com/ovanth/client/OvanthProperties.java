package com.ovanth.client;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ovanth connection configuration. Caller applications configure it in application.yml:
 * <pre>
 * ovanth:
 *   base-url: http://localhost:8898
 * </pre>
 */
@ConfigurationProperties(prefix = "ovanth")
public class OvanthProperties {

    private String baseUrl = "http://localhost:8898";
    private int connectTimeoutMs = 2000;
    private int readTimeoutMs = 120000;
    private String tenantId = "default";
    private String userId;
    /** Optional tool gateway token configured by the caller application. */
    private String toolToken;
    /** Access token issued by the ovanth platform after registration (/api/ai/register). */
    private String applicationToken;

    public String getToolToken() {
        return toolToken;
    }

    public void setToolToken(String toolToken) {
        this.toolToken = toolToken;
    }

    public String getApplicationToken() {
        return applicationToken;
    }

    public void setApplicationToken(String applicationToken) {
        this.applicationToken = applicationToken;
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
