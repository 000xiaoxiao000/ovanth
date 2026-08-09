package com.aiplatform.service.security;

import org.springframework.util.StringUtils;

public record RequestScope(String tenantId, String userId) {

    public static final String DEFAULT_TENANT = "default";

    public static RequestScope from(String tenantId, String userId) {
        return new RequestScope(
                StringUtils.hasText(tenantId) ? tenantId.trim() : DEFAULT_TENANT,
                StringUtils.hasText(userId) ? userId.trim() : null);
    }
}
