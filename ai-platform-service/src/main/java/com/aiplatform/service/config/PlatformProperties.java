package com.aiplatform.service.config;

import java.security.SecureRandom;
import java.util.Base64;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

@ConfigurationProperties(prefix = "platform")
public class PlatformProperties {

    private static final Logger log = LoggerFactory.getLogger(PlatformProperties.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private String adminToken;
    private String encryptionKey;
    private String frontendUrl;
    private String corsOrigins = "http://localhost:5173";

    @PostConstruct
    void initAdminToken() {
        if (!StringUtils.hasText(adminToken)) {
            adminToken = generateAdminToken();
            log.warn("AI platform admin token was not configured. Generated runtime admin token: {}", adminToken);
        }
    }

    public String getAdminToken() {
        return adminToken;
    }

    public void setAdminToken(String adminToken) {
        this.adminToken = adminToken;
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
