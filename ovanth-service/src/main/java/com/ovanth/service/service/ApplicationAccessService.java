package com.ovanth.service.service;

import com.ovanth.service.model.ApplicationRegistry;
import com.ovanth.service.repository.ApplicationRegistryRepository;
import org.springframework.stereotype.Service;

/**
 * 业务线接入准入控制（重构版：以 token 为唯一凭证）。
 *
 * <p>在 AgentRunner 等 AI 调用入口调用 {@link #check}，决定当前业务线是否允许使用平台能力。
 * 校验链（全部满足才放行）：已注册 → 状态为 ACTIVE → 已签发令牌 → 携带的令牌有效。
 * 任一不满足抛 {@link SecurityException}，由全局异常处理转为 403。</p>
 *
 * <p>平台侧通过「停用业务线」「吊销令牌」「重置令牌」三种动作控制是否继续提供 AI 能力，
 * 无需额外的 strict 开关——令牌校验默认常开。</p>
 */
@Service
public class ApplicationAccessService {

    private final ApplicationRegistryRepository registry;
    private final ApplicationRegistrationService registration;

    public ApplicationAccessService(ApplicationRegistryRepository registry,
                                   ApplicationRegistrationService registration) {
        this.registry = registry;
        this.registration = registration;
    }

    /**
     * 校验业务线是否有权调用平台能力。
     *
     * @param tenantId 当前租户
     * @param applicationId 调用方业务线标识
     * @param rawToken 调用方携带的明文令牌（X-Application-Token 头）
     * @throws SecurityException 未注册 / 已停用 / 令牌已吊销 / 令牌无效时抛出
     */
    public void check(String tenantId, String applicationId, String rawToken) {
        ApplicationRegistry app = registry.find(tenantId, applicationId).orElse(null);
        if (app == null) {
            throw new SecurityException("业务线未接入平台，请先调用 /api/ai/register 完成注册: " + applicationId);
        }
        if (!"ACTIVE".equalsIgnoreCase(app.getStatus())) {
            throw new SecurityException("业务线已停用，调用被拒绝: " + applicationId);
        }
        if (app.getToken() == null) {
            throw new SecurityException("业务线令牌已吊销，调用被拒绝: " + applicationId);
        }
        if (!registration.verify(tenantId, applicationId, rawToken)) {
            throw new SecurityException("业务线令牌无效，调用被拒绝: " + applicationId);
        }
    }

    /**
     * 接入自检（只读、不阻断）：返回当前业务线是否已注册、是否启用、令牌是否有效、是否被准入。
     * 供业务线侧 /api/ai/handshake 调用，让接入方确认自己是否成功关联平台、令牌是否可用。
     */
    public AccessStatus status(String tenantId, String applicationId, String rawToken) {
        ApplicationRegistry app = registry.find(tenantId, applicationId).orElse(null);
        boolean registered = app != null;
        boolean active = registered && "ACTIVE".equalsIgnoreCase(app.getStatus());
        boolean tokenValid = registered && app.getToken() != null
                && registration.verify(tenantId, applicationId, rawToken);
        boolean allowed = registered && active && tokenValid;
        String reason;
        if (!registered) {
            reason = "尚未注册：业务线未调用过 /api/ai/register";
        } else if (!active) {
            reason = "已注册但被停用";
        } else if (app.getToken() == null) {
            reason = "令牌已吊销，需重新注册或重置令牌";
        } else if (!tokenValid) {
            reason = "令牌无效，请检查 X-Application-Token 是否正确";
        } else {
            reason = "已接入 AI 能力平台，调用正常";
        }
        return new AccessStatus(applicationId, registered, active, tokenValid, allowed, reason);
    }

    public record AccessStatus(String applicationId, boolean registered, boolean active,
                               boolean tokenValid, boolean allowed, String reason) {
    }
}
