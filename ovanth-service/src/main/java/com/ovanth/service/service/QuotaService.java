package com.ovanth.service.service;

import com.ovanth.service.config.PlatformProperties;
import com.ovanth.service.repository.ApplicationRegistryRepository;
import com.ovanth.service.repository.TokenUsageRepository;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 配额限流：按业务线当日 token 配额拦截超额调用。
 *
 * <p>已用额度来自 {@link TokenUsageRepository#tokensSince}（当日 {@code token_usage} 聚合），
 * 限额取：沙箱业务线用 {@code sandbox-daily-tokens}，普通业务线优先用其 {@code daily_quota_tokens} 覆盖值，
 * 否则用全局 {@code daily-tokens-per-app}。配额关闭时不拦截。</p>
 */
@Service
public class QuotaService {

    private final TokenUsageRepository tokenUsage;
    private final ApplicationRegistryRepository registry;
    private final PlatformProperties props;

    public QuotaService(TokenUsageRepository tokenUsage, ApplicationRegistryRepository registry, PlatformProperties props) {
        this.tokenUsage = tokenUsage;
        this.registry = registry;
        this.props = props;
    }

    public void check(String tenant, String applicationId, long estimatedTokens, boolean sandbox) {
        if (!props.getQuota().isEnabled()) {
            return;
        }
        long limit = sandbox ? props.getQuota().getSandboxDailyTokens()
                : registry.find(tenant, applicationId)
                .map(r -> r.getDailyQuotaTokens() != null ? r.getDailyQuotaTokens() : props.getQuota().getDailyTokensPerApp())
                .orElse(props.getQuota().getDailyTokensPerApp());
        long used = tokenUsage.tokensSince(tenant, applicationId, startOfDay());
        if (used + estimatedTokens > limit) {
            throw new QuotaExceededException(applicationId, used, limit);
        }
    }

    private Timestamp startOfDay() {
        return Timestamp.valueOf(LocalDate.now(ZoneId.systemDefault()).atStartOfDay());
    }
}
