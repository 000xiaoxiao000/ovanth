package com.ovanth.service.api;

import com.ovanth.service.platform.tenant.TenantContext;
import com.ovanth.service.service.ApplicationRegistrationService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 业务线接入自检前的「主动注册」端点。
 *
 * <p>业务线（调用方，如 ourAccurateTest）调用本端点上报自身身份，平台签发令牌并返回明文令牌
 * （仅此一次）。之后业务线每次调用 AI 能力都需在 {@code X-Application-Token} 头携带该令牌。</p>
 *
 * <p>路径在 {@code /api/ai/**} 下，仅需 {@code X-Tenant-Id} 头（与正常 AI 调用一致），
 * 不需要 console token。注册幂等：重复注册会重新签发令牌并恢复 ACTIVE。</p>
 */
@RestController
@RequestMapping("/api/ai")
public class ApplicationRegisterController {

    private final ApplicationRegistrationService registration;

    public ApplicationRegisterController(ApplicationRegistrationService registration) {
        this.registration = registration;
    }

    @PostMapping("/register")
    public RegisterResult register(@RequestBody RegisterRequest req) {
        String tenant = TenantContext.currentTenant();
        if (req.applicationId() == null || req.applicationId().isBlank()) {
            throw new IllegalArgumentException("applicationId is required");
        }
        if (req.name() == null || req.name().isBlank()) {
            throw new IllegalArgumentException("name is required");
        }
        String token = registration.register(tenant, req.applicationId().trim(),
                req.name().trim(), req.owner(), req.description());
        return new RegisterResult(req.applicationId().trim(), token);
    }

    public record RegisterRequest(
            String applicationId,
            String name,
            String owner,
            String description) {
    }

    public record RegisterResult(String applicationId, String token) {
    }
}
