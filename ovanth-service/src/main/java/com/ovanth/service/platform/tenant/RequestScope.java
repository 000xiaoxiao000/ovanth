package com.ovanth.service.platform.tenant;

import org.springframework.util.StringUtils;

/**
 * 请求作用域：租户 + 用户。自 {@code com.ovanth.service.security} 迁入（设计 §5.2）。
 */
public record RequestScope(String tenantId, String userId) {

    public static final String DEFAULT_TENANT = "default";

    public static RequestScope from(String tenantId, String userId) {
        return new RequestScope(
                StringUtils.hasText(tenantId) ? tenantId.trim() : DEFAULT_TENANT,
                StringUtils.hasText(userId) ? userId.trim() : null);
    }
}
