package com.ovanth.service.platform.security;

import com.ovanth.service.config.PlatformProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Console 鉴权前置（设计 §8.4）：接管 {@code /api/console/**} 的口令校验，
 * 替代原来每个 Controller 方法首行的 {@code if (!authorized(token)) return 403;} 重复代码。
 *
 * <p>行为与改造前一致：未配置 {@code platform.console-token} 时放行（保持本地单机可用性）。</p>
 */
@Component
public class ConsoleTokenInterceptor implements HandlerInterceptor {

    public static final String CONSOLE_TOKEN_HEADER = "X-Console-Token";

    private final PlatformProperties platformProperties;

    public ConsoleTokenInterceptor(PlatformProperties platformProperties) {
        this.platformProperties = platformProperties;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!StringUtils.hasText(platformProperties.getConsoleToken())) {
            return true;
        }
        String token = request.getHeader(CONSOLE_TOKEN_HEADER);
        if (StringUtils.hasText(token) && platformProperties.getConsoleToken().equals(token.trim())) {
            return true;
        }
        response.sendError(HttpServletResponse.SC_FORBIDDEN);
        return false;
    }
}
