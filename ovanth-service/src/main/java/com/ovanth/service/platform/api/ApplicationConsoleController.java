package com.ovanth.service.platform.api;

import com.ovanth.service.model.ApplicationRegistry;
import com.ovanth.service.platform.tenant.TenantContext;
import com.ovanth.service.repository.ApplicationRegistryRepository;
import com.ovanth.service.repository.ApplicationUsageRepository;
import com.ovanth.service.repository.TokenSavingsRepository;
import com.ovanth.service.repository.TokenUsageRepository;
import com.ovanth.service.service.ApplicationRegistrationService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 业务线接入控制台 API（设计 §业务线接入模块，token 重构版）。
 * 回答：哪些业务线接入了平台、使用情况如何；并提供「停用 / 吊销令牌 / 重置令牌」控制。
 * 注册动作由业务线侧 /api/ai/register 主动发起，控制台负责查看与管控。
 */
@RestController
@RequestMapping("/api/console/applications")
public class ApplicationConsoleController {

    private final ApplicationRegistryRepository registry;
    private final ApplicationUsageRepository usage;
    private final TokenUsageRepository tokenUsage;
    private final TokenSavingsRepository savings;
    private final ApplicationRegistrationService registration;

    public ApplicationConsoleController(ApplicationRegistryRepository registry,
                                       ApplicationUsageRepository usage,
                                       TokenUsageRepository tokenUsage,
                                       TokenSavingsRepository savings,
                                       ApplicationRegistrationService registration) {
        this.registry = registry;
        this.usage = usage;
        this.tokenUsage = tokenUsage;
        this.savings = savings;
        this.registration = registration;
    }

    @GetMapping
    public List<ApplicationSummary> list() {
        String tenant = TenantContext.currentTenant();
        Map<String, ApplicationUsageRepository.UsageRow> usageMap = usage.usageByTenant(tenant).stream()
                .collect(Collectors.toMap(ApplicationUsageRepository.UsageRow::applicationId,
                        Function.identity()));
        Map<String, TokenUsageRepository.TokenTotal> tokenMap = tokenUsage.totalsByTenant(tenant);
        Map<String, TokenSavingsRepository.SavingTotal> savedMap = savings.mapByTenant(tenant);
        return registry.list(tenant).stream().map(r -> {
            ApplicationUsageRepository.UsageRow u = usageMap.get(r.getApplicationId());
            TokenUsageRepository.TokenTotal t = tokenMap.get(r.getApplicationId());
            TokenSavingsRepository.SavingTotal s = savedMap.get(r.getApplicationId());
            return new ApplicationSummary(r.getId(), r.getApplicationId(), r.getName(), r.getOwner(),
                    r.getStatus(), r.getToken() != null, u == null ? 0 : u.total(),
                    u == null ? 0 : u.success(), u == null ? 0 : u.failed(),
                    u == null ? null : u.lastActive(),
                    t == null ? 0 : t.promptTokens(), t == null ? 0 : t.completionTokens(),
                    t == null ? 0 : t.costCent(),
                    s == null ? 0 : s.savedPromptTokens(), s == null ? 0 : s.savedCompletionTokens(),
                    s == null ? 0 : s.savedCostCent());
        }).toList();
    }

    /** 省 token 杠杆 ROI 总览：按杠杆（CACHE_HIT / MODEL_ROUTING / CONTEXT_TRIM）聚合的节省量。 */
    @GetMapping("/savings")
    public List<TokenSavingsRepository.SavingTotal> savings() {
        return savings.totalsByTenant(TenantContext.currentTenant());
    }

    /**
     * 新增 / 更新业务线元数据。若是首次注册（库中无记录），平台同时签发令牌并在响应中返回明文令牌，
     * 管理员需将其交给对应业务线；若是更新已有记录，则不改动令牌。
     */
    @PostMapping
    public SaveResult save(@RequestBody ApplicationUpsertRequest req) {
        String tenant = TenantContext.currentTenant();
        boolean exists = registry.find(tenant, req.applicationId()).isPresent();
        if (!exists) {
            String token = registration.register(tenant, req.applicationId(), req.name(),
                    req.description(), req.owner());
            return new SaveResult(req.applicationId(), token);
        }
        registry.upsert(tenant, req.applicationId(), req.name(), req.description(),
                req.owner(), req.status() == null ? "ACTIVE" : req.status());
        return new SaveResult(req.applicationId(), null);
    }

    @GetMapping("/{applicationId}")
    public ApplicationDetail detail(@PathVariable String applicationId) {
        String tenant = TenantContext.currentTenant();
        ApplicationRegistry r = registry.find(tenant, applicationId).orElseThrow(
                () -> new IllegalArgumentException("application not found: " + applicationId));
        ApplicationUsageRepository.UsageRow u = usage.usageByTenant(tenant).stream()
                .filter(x -> x.applicationId().equals(applicationId))
                .findFirst().orElse(null);
        TokenUsageRepository.TokenTotal t = tokenUsage.totalsByTenant(tenant).get(applicationId);
        TokenSavingsRepository.SavingTotal s = savings.mapByTenant(tenant).get(applicationId);
        return new ApplicationDetail(r.getApplicationId(), r.getName(), r.getDescription(),
                r.getOwner(), r.getStatus(), r.getToken() != null,
                u == null ? 0 : u.total(), u == null ? 0 : u.success(),
                u == null ? 0 : u.failed(), u == null ? null : u.lastActive(),
                t == null ? 0 : t.promptTokens(), t == null ? 0 : t.completionTokens(),
                t == null ? 0 : t.costCent(),
                s == null ? 0 : s.savedPromptTokens(), s == null ? 0 : s.savedCompletionTokens(),
                s == null ? 0 : s.savedCostCent());
    }

    @PostMapping("/{applicationId}/deactivate")
    public Map<String, String> deactivate(@PathVariable String applicationId) {
        String tenant = TenantContext.currentTenant();
        registry.deactivate(tenant, applicationId);
        return Map.of("applicationId", applicationId, "status", "deactivated");
    }

    /** 吊销令牌：清空凭证，该业务线后续调用将被拒绝（不影响历史记录）。可重置令牌恢复。 */
    @PostMapping("/{applicationId}/revoke-token")
    public Map<String, String> revokeToken(@PathVariable String applicationId) {
        String tenant = TenantContext.currentTenant();
        registration.revoke(tenant, applicationId);
        return Map.of("applicationId", applicationId, "token", "revoked");
    }

    /** 重置令牌：生成新令牌并恢复 ACTIVE，明文令牌仅在响应返回一次。 */
    @PostMapping("/{applicationId}/rotate-token")
    public Map<String, String> rotateToken(@PathVariable String applicationId) {
        String tenant = TenantContext.currentTenant();
        String token = registration.rotate(tenant, applicationId);
        return Map.of("applicationId", applicationId, "token", token);
    }

    public record ApplicationSummary(Long id, String applicationId, String name, String owner,
                                     String status, boolean tokenActive, long total, long success,
                                     long failed, OffsetDateTime lastActive,
                                     long tokenPromptTokens, long tokenCompletionTokens, long tokenCostCent,
                                     long savedPromptTokens, long savedCompletionTokens, long savedCostCent) {
    }

    public record ApplicationDetail(String applicationId, String name, String description, String owner,
                                    String status, boolean tokenActive, long total, long success,
                                    long failed, OffsetDateTime lastActive,
                                    long tokenPromptTokens, long tokenCompletionTokens, long tokenCostCent,
                                    long savedPromptTokens, long savedCompletionTokens, long savedCostCent) {
    }

    public record SaveResult(String applicationId, String token) {
    }

    public record ApplicationUpsertRequest(String applicationId, String name, String description,
                                           String owner, String status) {
    }
}
