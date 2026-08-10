package com.ovanth.service.platform.tenant;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 租户上下文过滤器（原 {@code security/RequestScopeFilter} 改名，设计 §8.3）。
 * 每个请求从 {@code X-Tenant-Id} / {@code X-User-Id} 头解析 {@link RequestScope} 写入
 * {@link TenantContext}，请求结束后清理。「缺省 default」只在这里发生。
 */
@Component
public class TenantContextFilter extends OncePerRequestFilter {

    public static final String TENANT_HEADER = "X-Tenant-Id";
    public static final String USER_HEADER = "X-User-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        TenantContext.set(RequestScope.from(request.getHeader(TENANT_HEADER), request.getHeader(USER_HEADER)));
        try {
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }
}
