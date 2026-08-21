package com.ovanth.service.service;

import com.ovanth.service.config.PlatformProperties;
import com.ovanth.service.model.ApplicationRegistry;
import com.ovanth.service.repository.ApplicationRegistryRepository;
import org.springframework.stereotype.Service;

/**
 * 业务线接入准入控制（重构版：以 token 为唯一凭证 + 沙箱模式）。
 *
 * <p>{@link #check} 决定当前业务线是否允许使用平台能力，并返回 {@link AccessDecision}：
 * 校验链（全部满足才按正常放行）—— 已注册 → 状态 ACTIVE → 已签发令牌 → 携带令牌有效。
 * 任一不满足时，按 {@code platform.access-mode} 处置：</p>
 * <ul>
 *   <li>STRICT：拦截（默认，向后兼容历史行为）。</li>
 *   <li>SANDBOX：放行但未注册业务线限廉价模型 + 小配额，并惰性建 SANDBOX 占位行以便计量可见。</li>
 *   <li>PERMISSIVE：放行，使用默认模型与默认配额，仅做计量不做限制。</li>
 * </ul>
 *
 * <p>已注册但被显式停用（INACTIVE）的业务线始终拦截（管理员明确动作优先于沙箱）。</p>
 */
@Service
public class ApplicationAccessService {

    private final ApplicationRegistryRepository registry;
    private final ApplicationRegistrationService registration;
    private final PlatformProperties props;

    public ApplicationAccessService(ApplicationRegistryRepository registry,
                                   ApplicationRegistrationService registration,
                                   PlatformProperties props) {
        this.registry = registry;
        this.registration = registration;
        this.props = props;
    }

    /**
     * 校验业务线是否有权调用平台能力，并返回本次接入决策。
     *
     * @param tenantId 当前租户
     * @param applicationId 调用方业务线标识
     * @param rawToken 调用方携带的明文令牌（X-Application-Token 头）
     * @throws SecurityException STRICT 模式下未注册 / 已停用 / 令牌无效时抛出
     */
    public AccessDecision check(String tenantId, String applicationId, String rawToken) {
        PlatformProperties.AccessMode mode = props.getAccessMode();
        ApplicationRegistry app = registry.find(tenantId, applicationId).orElse(null);

        if (app != null && "ACTIVE".equalsIgnoreCase(app.getStatus()) && app.getToken() != null
                && registration.verify(tenantId, applicationId, rawToken)) {
            long quota = app.getDailyQuotaTokens() != null
                    ? app.getDailyQuotaTokens() : props.getQuota().getDailyTokensPerApp();
            return new AccessDecision(true, false, null, quota, "ok", mode.name());
        }

        // 已注册但被显式停用：管理员明确动作，任何模式都拦截
        if (app != null && !"ACTIVE".equalsIgnoreCase(app.getStatus()) && !"SANDBOX".equalsIgnoreCase(app.getStatus())) {
            throw new SecurityException("业务线已停用，调用被拒绝: " + applicationId);
        }

        // 沙箱惰性占位行：按沙箱策略放行
        if (app != null && "SANDBOX".equalsIgnoreCase(app.getStatus())) {
            return new AccessDecision(true, true, props.getModelRouter().getSandboxTier(),
                    props.getQuota().getSandboxDailyTokens(), "sandbox (auto row)", mode.name());
        }

        return switch (mode) {
            case STRICT -> throw new SecurityException(unregisteredReason(applicationId, app));
            case SANDBOX -> {
                registry.ensureSandboxRow(tenantId, applicationId);
                yield new AccessDecision(true, true, props.getModelRouter().getSandboxTier(),
                        props.getQuota().getSandboxDailyTokens(), "sandbox (unregistered)", mode.name());
            }
            case PERMISSIVE -> new AccessDecision(true, false, null, props.getQuota().getDailyTokensPerApp(),
                    "permissive (unregistered allowed)", mode.name());
        };
    }

    private String unregisteredReason(String applicationId, ApplicationRegistry app) {
        if (app == null) {
            return "业务线未接入平台，请先调用 /api/ai/register 完成注册: " + applicationId;
        }
        if ("ACTIVE".equalsIgnoreCase(app.getStatus()) && app.getToken() != null) {
            return "业务线令牌无效，调用被拒绝: " + applicationId;
        }
        return "业务线未接入平台，调用被拒绝（STRICT 模式）: " + applicationId;
    }

    /**
     * 接入自检（只读、不阻断）：返回当前业务线是否已注册、是否启用、令牌是否有效、是否被准入、
     * 以及平台当前的准入模式（accessMode）。
     */
    public AccessStatus status(String tenantId, String applicationId, String rawToken) {
        ApplicationRegistry app = registry.find(tenantId, applicationId).orElse(null);
        boolean registered = app != null;
        boolean active = registered && "ACTIVE".equalsIgnoreCase(app.getStatus());
        boolean sandbox = registered && "SANDBOX".equalsIgnoreCase(app.getStatus());
        boolean tokenValid = registered && app.getToken() != null
                && registration.verify(tenantId, applicationId, rawToken);
        boolean allowed = registered && (active || sandbox) && tokenValid;
        String reason;
        if (!registered) {
            reason = "尚未注册：业务线未调用过 /api/ai/register";
        } else if (sandbox) {
            reason = "沙箱占位业务线（未注册但被沙箱模式放行）";
        } else if (!active) {
            reason = "已注册但被停用";
        } else if (app.getToken() == null) {
            reason = "令牌已吊销，需重新注册或重置令牌";
        } else if (!tokenValid) {
            reason = "令牌无效，请检查 X-Application-Token 是否正确";
        } else {
            reason = "已接入 AI 能力平台，调用正常";
        }
        return new AccessStatus(applicationId, registered, active, tokenValid, allowed,
                props.getAccessMode().name(), reason);
    }

    public record AccessStatus(String applicationId, boolean registered, boolean active,
                               boolean tokenValid, boolean allowed, String accessMode, String reason) {
    }
}
