package com.ovanth.service.api;

import com.ovanth.service.platform.tenant.TenantContext;
import com.ovanth.service.service.ApplicationAccessService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 业务线接入自检端点。
 *
 * <p>业务线（调用方）通过 ovanth-client 的 {@code handshake(applicationId)} 调用本端点，
 * 在不发起任何 AI 任务的前提下确认自己是否已注册、令牌是否有效、是否被准入。</p>
 *
 * <p>路径在 {@code /api/ai/**} 下，仅需 {@code X-Tenant-Id} 头，无需 console token；永远返回 200，
 * 把「是否准入」通过 body 告知调用方，而不是像任务入口那样直接抛 403。</p>
 */
@RestController
@RequestMapping("/api/ai/handshake")
public class ApplicationHandshakeController {

    private final ApplicationAccessService access;

    public ApplicationHandshakeController(ApplicationAccessService access) {
        this.access = access;
    }

    @GetMapping
    public ApplicationAccessService.AccessStatus handshake(
            @RequestParam String applicationId,
            @RequestHeader(value = "X-Application-Token", required = false) String token) {
        return access.status(TenantContext.currentTenant(), applicationId, token);
    }
}
