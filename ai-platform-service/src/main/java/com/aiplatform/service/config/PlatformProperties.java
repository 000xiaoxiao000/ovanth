package com.aiplatform.service.config;

import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

@ConfigurationProperties(prefix = "platform")
public class PlatformProperties {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private String adminToken;
    private String encryptionKey;
    private String frontendUrl;
    private String corsOrigins = "http://localhost:5173";

    public synchronized String getAdminToken() {
        return adminToken;
    }

    public void setAdminToken(String adminToken) {
        this.adminToken = adminToken;
    }

    public synchronized boolean hasAdminToken() {
        return StringUtils.hasText(adminToken);
    }

    public synchronized String generateRuntimeAdminToken() {
        if (!hasAdminToken()) {
            adminToken = generateAdminToken();
        }
        return adminToken;
    }

    public String getEncryptionKey() {
        return encryptionKey;
    }

    public void setEncryptionKey(String encryptionKey) {
        this.encryptionKey = encryptionKey;
    }

    public String getFrontendUrl() {
        return frontendUrl;
    }

    public void setFrontendUrl(String frontendUrl) {
        this.frontendUrl = frontendUrl;
    }

    public String getCorsOrigins() {
        return corsOrigins;
    }

    public void setCorsOrigins(String corsOrigins) {
        this.corsOrigins = corsOrigins;
    }

    private String generateAdminToken() {
        byte[] bytes = new byte[24];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
