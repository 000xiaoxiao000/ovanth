package com.ovanth.service.agent;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ovanth.service.capability.domain.ResolvedCapability;
import com.ovanth.service.capability.exec.CapabilityExecutorRegistry;
import com.ovanth.service.capability.exec.ExecutionPlan;
import com.ovanth.service.capability.service.CapabilityResolveService;
import com.ovanth.service.config.PlatformProperties;
import com.ovanth.service.llm.ContextTrimmer;
import com.ovanth.service.llm.ModelClient;
import com.ovanth.service.llm.ModelRouter;
import com.ovanth.service.llm.cache.ResponseCache;
import com.ovanth.service.model.AiTaskRequest;
import com.ovanth.service.platform.tenant.RequestScope;
import com.ovanth.service.platform.tenant.TenantContext;
import com.ovanth.service.repository.AiDraftRepository;
import com.ovanth.service.repository.TokenSavingsRepository;
import com.ovanth.service.repository.TokenUsageRepository;
import com.ovanth.service.service.AccessDecision;
import com.ovanth.service.service.ApplicationAccessService;
import com.ovanth.service.service.ModelProviderService;
import com.ovanth.service.service.QuotaService;
import com.ovanth.service.tool.ToolGatewayClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * Agent 任务执行器（设计 §7.2 / §10.1 / §11 / 四杠杆 / 沙箱）。
 * 解析链路改用 {@link CapabilityResolveService}（四级优先级链）；执行分流改用 {@link CapabilityExecutorRegistry}。
 *
 * 接入控制：submit/execute 入口调用 {@link ApplicationAccessService#check} 返回 {@link AccessDecision}，
 * 在 chat 路径依次应用四杠杆并计量 ROI：
 *   1) 上下文裁剪（ContextTrimmer）→ 省 prompt token
 *   2) 模型分级路由（ModelRouter）→ 简单任务走廉价模型
 *   3) 配额限流（QuotaService）→ 超每日配额拦截（429）
 *   4) 结果/语义缓存（ResponseCache）→ 相同/相似 prompt 直接返回，零 token
 * 每道杠杆的节省写入 {@link TokenSavingsRepository}（token_savings），供控制台量化 ROI。
 */
@Service
public class AgentRunner {

    private static final Logger log = LoggerFactory.getLogger(AgentRunner.class);

    private final AiDraftRepository repository;
    private final ObjectMapper objectMapper;
    private final Executor executor;
    private final ModelClient modelClient;
    private final ToolGatewayClient toolGatewayClient;
    private final CapabilityResolveService resolveService;
    private final CapabilityExecutorRegistry executorRegistry;
    private final ApplicationAccessService accessService;
    private final TokenUsageRepository tokenUsageRepository;
    private final ModelRouter modelRouter;
    private final ContextTrimmer contextTrimmer;
    private final ResponseCache responseCache;
    private final QuotaService quotaService;
    private final TokenSavingsRepository savingsRepository;
    private final PlatformProperties props;
    private final Map<String, AgentHandler> handlers = new LinkedHashMap<>();
    private final ThreadLocal<ResolvedCapability> currentCapability = new ThreadLocal<>();
    private final ThreadLocal<AccessDecision> currentDecision = new ThreadLocal<>();

    public AgentRunner(AiDraftRepository repository,
                       ObjectMapper objectMapper,
                       @Qualifier("aiTaskExecutor") Executor executor,
                       ModelClient modelClient,
                       ToolGatewayClient toolGatewayClient,
                       CapabilityResolveService resolveService,
                       CapabilityExecutorRegistry executorRegistry,
                       ApplicationAccessService accessService,
                       TokenUsageRepository tokenUsageRepository,
                       ModelRouter modelRouter,
                       ContextTrimmer contextTrimmer,
                       ResponseCache responseCache,
                       QuotaService quotaService,
                       TokenSavingsRepository savingsRepository,
                       PlatformProperties props) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.executor = executor;
        this.modelClient = modelClient;
        this.toolGatewayClient = toolGatewayClient;
        this.resolveService = resolveService;
        this.executorRegistry = executorRegistry;
        this.accessService = accessService;
        this.tokenUsageRepository = tokenUsageRepository;
        this.modelRouter = modelRouter;
        this.contextTrimmer = contextTrimmer;
        this.responseCache = responseCache;
        this.quotaService = quotaService;
        this.savingsRepository = savingsRepository;
        this.props = props;
        handlers.put("chat", this::chat);
        handlers.put("model.generate", this::chat);
        handlers.put("skill.run", this::chat);
        handlers.put("tool.call", request -> toJson(toolGatewayClient.call(objectMap(
                request.getContext().get("toolRequest")))));
        handlers.put("echo", request -> toJson(request.getContext()));
    }

    public String submit(AiTaskRequest request, String token) {
        validate(request);
        String tenant = TenantContext.currentTenant();
        AccessDecision decision = accessService.check(tenant, request.getApplicationId(), token);
        ResolvedCapability resolved = resolveSkill(request);
        if (resolved != null) {
            request.setSkillKey(resolved.skillKey());
            request.setSkillVersion(resolved.skillVersion());
        }
        String taskId = UUID.randomUUID().toString().replace("-", "");
        RequestScope scope = TenantContext.current();
        repository.create(taskId, request, toJson(request.getContext()), scope);
        executor.execute(TenantContext.propagate(() -> run(taskId, request, resolved, decision)));
        return taskId;
    }

    public String execute(AiTaskRequest request, String token) throws Exception {
        validate(request);
        String tenant = TenantContext.currentTenant();
        AccessDecision decision = accessService.check(tenant, request.getApplicationId(), token);
        ResolvedCapability resolved = resolveSkill(request);
        currentCapability.set(resolved);
        currentDecision.set(decision);
        try {
            return normalizeJson(handler(request).handle(request));
        } finally {
            currentCapability.remove();
            currentDecision.remove();
        }
    }

    private void run(String taskId, AiTaskRequest request, ResolvedCapability resolved, AccessDecision decision) {
        currentCapability.set(resolved);
        currentDecision.set(decision);
        repository.markRunning(taskId);
        try {
            repository.markDone(taskId, normalizeJson(handler(request).handle(request)));
        } catch (Exception e) {
            log.error("AI task failed, taskId={} intent={} appId={}", taskId, request.getIntent(), request.getApplicationId(), e);
            repository.markFailed(taskId, e.getMessage());
        } finally {
            currentCapability.remove();
            currentDecision.remove();
        }
    }

    private AgentHandler handler(AiTaskRequest request) {
        String intent = request.getIntent();
        if (intent == null || "chat".equals(intent) || "model.generate".equals(intent)
                || "skill.run".equals(intent) || !handlers.containsKey(intent)) {
            return this::chat;
        }
        return handlers.get(intent);
    }

    private String chat(AiTaskRequest request) {
        Map<String, Object> context = request.getContext();
        ResolvedCapability resolved = currentCapability.get();
        AccessDecision decision = currentDecision.get();
        ExecutionPlan plan = null;
        String system0;
        if (resolved != null) {
            plan = executorRegistry.forKind(resolved.kind()).plan(resolved, request);
            system0 = plan.systemPrompt();
        } else {
            system0 = text(context.get("system"), "You are a helpful AI assistant.");
        }
        String user0 = text(context.get("user"), text(context.get("input"), ""));
        Object toolRequest = context.get("toolRequest");
        if (toolRequest != null) {
            user0 = user0 + "\n\n工具返回：\n" + callTool(toolRequest);
        }

        String tenant = TenantContext.currentTenant();
        String appId = request.getApplicationId();

        // 杠杆 1：上下文裁剪
        ContextTrimmer.TrimResult trimmed = contextTrimmer.trim(system0, user0);
        String system = trimmed.system();
        String user = trimmed.user();

        // 杠杆 2：模型分级路由（沙箱强制廉价档位）
        String forcedTier = decision != null && decision.sandbox()
                ? props.getModelRouter().getSandboxTier()
                : (decision != null ? decision.forcedTier() : null);
        ModelRouter.RoutedModel routed = modelRouter.route(request, forcedTier);

        // 杠杆 3：配额限流（调用前预估）
        long estimatedTokens = estimateTokens(system.length() + user.length()) + 2000L;
        quotaService.check(tenant, appId, estimatedTokens, decision != null && decision.sandbox());

        // 杠杆 4：结果/语义缓存 + 真实模型调用
        ResponseCache.CacheOutcome outcome = responseCache.getOrCompute(
                tenant, appId, routed.provider().model(), system, user,
                () -> modelClient.generateWithUsage(system, user, routed.provider()));

        String generated;
        if (outcome.hit()) {
            generated = outcome.result().text();
            long savedPrompt = outcome.savedPromptTokens();
            long savedCompletion = outcome.savedCompletionTokens();
            long cost = costCent(routed.provider().model(), savedPrompt, savedCompletion);
            savingsRepository.save(tenant, appId, "CACHE_HIT", routed.provider().model(),
                    savedPrompt, savedCompletion, cost);
        } else {
            ModelClient.GenerationResult result = outcome.result();
            generated = result.text();
            if (result.hasUsage()) {
                tokenUsageRepository.save(tenant, appId, result.model(),
                        result.promptTokens() != null ? result.promptTokens() : 0L,
                        result.completionTokens() != null ? result.completionTokens() : 0L);
                // 杠杆 2 续：路由到更廉价模型的实际节省
                if (routed.cheaperThanDefault()) {
                    long prompt = result.promptTokens() != null ? result.promptTokens() : 0L;
                    long completion = result.completionTokens() != null ? result.completionTokens() : 0L;
                    long deltaCost = routingSavedCost(result.model(), prompt, completion);
                    if (deltaCost > 0) {
                        savingsRepository.save(tenant, appId, "MODEL_ROUTING", result.model(), prompt, completion, deltaCost);
                    }
                }
            }
        }

        // 杠杆 1 续：裁剪节省（无论缓存是否命中都记录）
        if (trimmed.savedTokens() > 0) {
            String refModel = referenceModel(routed);
            long cost = costCent(refModel, trimmed.savedTokens(), 0);
            savingsRepository.save(tenant, appId, "CONTEXT_TRIM", refModel, trimmed.savedTokens(), 0, cost);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("text", generated);
        if (resolved != null) {
            body.put("skillKey", resolved.skillKey());
            body.put("skillVersion", resolved.skillVersion());
            Map<String, Object> capabilityMeta = new LinkedHashMap<>();
            capabilityMeta.put("kind", resolved.kind().name());
            capabilityMeta.put("degraded", plan.degraded());
            if (plan.degradeReason() != null) {
                capabilityMeta.put("degradeReason", plan.degradeReason());
            }
            body.put("capability", capabilityMeta);
        }
        return toJson(body);
    }

    private String referenceModel(ModelRouter.RoutedModel routed) {
        PlatformProperties.ModelRouterConfig cfg = props.getModelRouter();
        String def = cfg.getTiers().containsKey(cfg.getDefaultTier())
                ? cfg.getTiers().get(cfg.getDefaultTier()).getModel() : null;
        return def != null ? def : routed.provider().model();
    }

    private String callTool(Object toolRequest) {
        try {
            return toJson(toolGatewayClient.call(objectMap(toolRequest)));
        } catch (RuntimeException e) {
            throw new IllegalStateException("business asset tool call failed: " + e.getMessage(), e);
        }
    }

    private void validate(AiTaskRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("request is required");
        }
        if (!StringUtils.hasText(request.getApplicationId())) {
            throw new IllegalArgumentException("applicationId is required");
        }
        if (!StringUtils.hasText(request.getIntent())) {
            throw new IllegalArgumentException("intent is required");
        }
    }

    private ResolvedCapability resolveSkill(AiTaskRequest request) {
        return resolveService.resolve(TenantContext.currentTenant(), request);
    }

    private String normalizeJson(String value) {
        if (!StringUtils.hasText(value)) {
            return "{}";
        }
        try {
            objectMapper.readTree(value);
            return value;
        } catch (JsonProcessingException ignored) {
            return toJson(Map.of("text", value));
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value == null ? Map.of() : value);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("failed to serialize JSON", e);
        }
    }

    private Map<String, Object> objectMap(Object value) {
        if (value == null) {
            return Map.of();
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            map.forEach((key, item) -> {
                if (key != null) {
                    result.put(String.valueOf(key), item);
                }
            });
            return result;
        }
        return objectMapper.convertValue(value, new com.fasterxml.jackson.core.type.TypeReference<>() {
        });
    }

    private String text(Object value, String fallback) {
        if (value == null || !StringUtils.hasText(String.valueOf(value))) {
            return fallback;
        }
        return String.valueOf(value);
    }

    private long costCent(String model, long prompt, long completion) {
        PlatformProperties.ModelPrice p = props.getTokenPricing().get(model);
        if (p == null) {
            return 0L;
        }
        return (long) (prompt * p.inputCentPer1k() / 1000.0 + completion * p.outputCentPer1k() / 1000.0);
    }

    private long routingSavedCost(String chosenModel, long prompt, long completion) {
        PlatformProperties.ModelRouterConfig cfg = props.getModelRouter();
        String def = cfg.getTiers().containsKey(cfg.getDefaultTier())
                ? cfg.getTiers().get(cfg.getDefaultTier()).getModel() : null;
        if (def == null || def.equals(chosenModel)) {
            return 0L;
        }
        PlatformProperties.ModelPrice dp = props.getTokenPricing().get(def);
        PlatformProperties.ModelPrice cp = props.getTokenPricing().get(chosenModel);
        if (dp == null || cp == null) {
            return 0L;
        }
        long defCost = (long) (prompt * dp.inputCentPer1k() / 1000.0 + completion * dp.outputCentPer1k() / 1000.0);
        long chosenCost = (long) (prompt * cp.inputCentPer1k() / 1000.0 + completion * cp.outputCentPer1k() / 1000.0);
        return Math.max(0, defCost - chosenCost);
    }

    private static long estimateTokens(long chars) {
        return Math.max(0, chars / 4);
    }

    @FunctionalInterface
    private interface AgentHandler {
        String handle(AiTaskRequest request);
    }
}
