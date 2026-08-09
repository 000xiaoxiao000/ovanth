package com.aiplatform.service.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class RequestScopeFilter extends OncePerRequestFilter {

    public static final String TENANT_HEADER = "X-Tenant-Id";
    public static final String USER_HEADER = "X-User-Id";

    private static final ThreadLocal<RequestScope> CURRENT = new ThreadLocal<>();

    public static RequestScope current() {
        RequestScope scope = CURRENT.get();
        return scope == null ? RequestScope.from(null, null) : scope;
    }

    public static void set(RequestScope scope) {
        CURRENT.set(scope);
    }

    public static void clear() {
        CURRENT.remove();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        CURRENT.set(RequestScope.from(request.getHeader(TENANT_HEADER), request.getHeader(USER_HEADER)));
        try {
            filterChain.doFilter(request, response);
        } finally {
            clear();
        }
    }
}
