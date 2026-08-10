package com.ovanth.service.agent;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ovanth.service.capability.domain.ResolvedCapability;
import com.ovanth.service.capability.exec.CapabilityExecutorRegistry;
import com.ovanth.service.capability.exec.ExecutionPlan;
import com.ovanth.service.capability.service.CapabilityResolveService;
import com.ovanth.service.llm.ModelClient;
import com.ovanth.service.model.AiTaskRequest;
import com.ovanth.service.platform.tenant.RequestScope;
import com.ovanth.service.platform.tenant.TenantContext;
import com.ovanth.service.repository.AiDraftRepository;
import com.ovanth.service.tool.ToolGatewayClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * Agent 任务执行器（设计 §7.2 / §10.1 接入点调整）。
 * 解析链路改用 {@link CapabilityResolveService}（四级优先级链，修复 P2）；
 * 执行分流改用 {@link CapabilityExecutorRegistry}（PROMPT/TOOL/FLOW，显式降级，修复 P1）；
 * 异步上下文传播改用 {@link TenantContext#propagate}（修复 P8）。
 */
@Service
public class AgentRunner {

    private final AiDraftRepository repository;
    private final ObjectMapper objectMapper;
    private final Executor executor;
    private final ModelClient modelClient;
    private final ToolGatewayClient toolGatewayClient;
    private final CapabilityResolveService resolveService;
    private final CapabilityExecutorRegistry executorRegistry;
    private final Map<String, AgentHandler> handlers = new LinkedHashMap<>();
    private final ThreadLocal<ResolvedCapability> currentCapability = new ThreadLocal<>();

    public AgentRunner(AiDraftRepository repository,
                       ObjectMapper objectMapper,
                       @Qualifier("aiTaskExecutor") Executor executor,
                       ModelClient modelClient,
                       ToolGatewayClient toolGatewayClient,
                       CapabilityResolveService resolveService,
                       CapabilityExecutorRegistry executorRegistry) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.executor = executor;
        this.modelClient = modelClient;
        this.toolGatewayClient = toolGatewayClient;
        this.resolveService = resolveService;
        this.executorRegistry = executorRegistry;
        handlers.put("chat", this::chat);
        handlers.put("model.generate", this::chat);
        handlers.put("skill.run", this::chat);
        handlers.put("tool.call", request -> toJson(toolGatewayClient.call(objectMap(
                request.getContext().get("toolRequest")))));
        handlers.put("echo", request -> toJson(request.getContext()));
    }

    public String submit(AiTaskRequest request) {
        validate(request);
        ResolvedCapability resolved = resolveSkill(request);
        if (resolved != null) {
            request.setSkillKey(resolved.skillKey());
            request.setSkillVersion(resolved.skillVersion());
        }
        String taskId = UUID.randomUUID().toString().replace("-", "");
        RequestScope scope = TenantContext.current();
        repository.create(taskId, request, toJson(request.getContext()), scope);
        executor.execute(TenantContext.propagate(() -> run(taskId, request, resolved)));
        return taskId;
    }

    public String execute(AiTaskRequest request) throws Exception {
        validate(request);
        ResolvedCapability resolved = resolveSkill(request);
        currentCapability.set(resolved);
        try {
            return normalizeJson(handler(request).handle(request));
        } finally {
            currentCapability.remove();
        }
    }

    private void run(String taskId, AiTaskRequest request, ResolvedCapability resolved) {
        currentCapability.set(resolved);
        repository.markRunning(taskId);
        try {
            repository.markDone(taskId, normalizeJson(handler(request).handle(request)));
        } catch (Exception e) {
            repository.markFailed(taskId, e.getMessage());
        } finally {
            currentCapability.remove();
        }
    }

    private AgentHandler handler(AiTaskRequest request) {
        AgentHandler agentHandler = handlers.get(request.getIntent());
        if (agentHandler == null) {
            // Business applications may use domain-specific intents while the platform
            // remains generic. Those intents still use the standard chat execution path.
            return this::chat;
        }
        return agentHandler;
    }

    private String chat(AiTaskRequest request) {
        Map<String, Object> context = request.getContext();
        ResolvedCapability resolved = currentCapability.get();
        ExecutionPlan plan = null;
        String system;
        if (resolved != null) {
            plan = executorRegistry.forKind(resolved.kind()).plan(resolved, request);
            system = plan.systemPrompt();
        } else {
            system = text(context.get("system"), "You are a helpful AI assistant.");
        }
        String user = text(context.get("user"), text(context.get("input"), ""));
        Object toolRequest = context.get("toolRequest");
        if (toolRequest != null) {
            user = user + "\n\n工具返回：\n" + callTool(toolRequest);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("text", modelClient.generate(system, user));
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
}
