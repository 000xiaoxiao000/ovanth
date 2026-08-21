package com.ovanth.service.service;

/**
 * 接入决策：{@link ApplicationAccessService#check} 的返回结果。
 * AgentRunner 依据它决定是否放行、是否进入沙箱、强制使用哪个模型档位、以及本次配额上限。
 */
public record AccessDecision(
        boolean allowed,
        boolean sandbox,
        String forcedTier,
        long quotaTokens,
        String reason,
        String accessMode) {
}
