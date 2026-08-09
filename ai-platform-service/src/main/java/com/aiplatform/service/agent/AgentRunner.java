package com.aiplatform.service.agent;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.aiplatform.service.llm.ModelClient;
import com.aiplatform.service.model.AiTaskRequest;
import com.aiplatform.service.repository.AiDraftRepository;
import com.aiplatform.service.security.RequestScope;
import com.aiplatform.service.security.RequestScopeFilter;
import com.aiplatform.service.skill.ResolvedSkill;
import com.aiplatform.service.skill.SkillCatalogService;
import com.aiplatform.service.tool.ToolGatewayClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;

@Service
public class AgentRunner {

    private final AiDraftRepository repository;
    private final ObjectMapper objectMapper;
    private final Executor executor;
    private final ModelClient modelClient;
    private final ToolGatewayClient toolGatewayClient;
    private final SkillCatalogService skillCatalogService;
    private final Map<String, AgentHandler> handlers = new LinkedHashMap<>();
    private final ThreadLocal<ResolvedSkill> currentSkill = new ThreadLocal<>();

    public AgentRunner(AiDraftRepository repository,
                       ObjectMapper objectMapper,
                       @Qualifier("aiTaskExecutor") Executor executor,
                       ModelClient modelClient,
                       ToolGatewayClient toolGatewayClient,
                       SkillCatalogService skillCatalogService) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.executor = executor;
        this.modelClient = modelClient;
        this.toolGatewayClient = toolGatewayClient;
        this.skillCatalogService = skillCatalogService;
        handlers.put("chat", this::chat);
        handlers.put("model.generate", this::chat);
        handlers.put("skill.run", this::chat);
        handlers.put("tool.call", request -> toJson(toolGatewayClient.call(objectMap(
                request.getContext().get("toolRequest")))));
        handlers.put("echo", request -> toJson(request.getContext()));
    }

    public String submit(AiTaskRequest request) {
        validate(request);
        ResolvedSkill resolvedSkill = resolveSkill(request);
        if (resolvedSkill != null) {
            request.setSkillKey(resolvedSkill.skillKey());
            request.setSkillVersion(resolvedSkill.skillVersion());
        }
        String taskId = UUID.randomUUID().toString().replace("-", "");
        RequestScope scope = RequestScopeFilter.current();
        repository.create(taskId, request, toJson(request.getContext()), scope);
        executor.execute(() -> run(taskId, request, scope, resolvedSkill));
        return taskId;
    }

    public String execute(AiTaskRequest request) throws Exception {
        validate(request);
        ResolvedSkill resolvedSkill = resolveSkill(request);
        currentSkill.set(resolvedSkill);
        try {
            return normalizeJson(handler(request).handle(request));
        } finally {
            currentSkill.remove();
        }
    }

    private void run(String taskId, AiTaskRequest request, RequestScope scope, ResolvedSkill resolvedSkill) {
        RequestScopeFilter.set(scope);
        currentSkill.set(resolvedSkill);
        repository.markRunning(taskId);
        try {
            repository.markDone(taskId, normalizeJson(handler(request).handle(request)));
        } catch (Exception e) {
            repository.markFailed(taskId, e.getMessage());
        } finally {
            currentSkill.remove();
            RequestScopeFilter.clear();
        }
    }

    private AgentHandler handler(AiTaskRequest request) {
        AgentHandler handler = handlers.get(request.getIntent());
        if (handler == null) {
            // Business applications may use domain-specific intents while the platform
            // remains generic. Those intents still use the standard chat execution path.
            return this::chat;
        }
        return handler;
    }

    private String chat(AiTaskRequest request) {
        Map<String, Object> context = request.getContext();
        String system = text(context.get("system"), "You are a helpful AI assistant.");
        ResolvedSkill resolvedSkill = currentSkill.get();
        if (resolvedSkill != null) {
            system = resolvedSkill.buildSystemPrompt(system);
        }
        String user = text(context.get("user"), text(context.get("input"), ""));
        Object toolRequest = context.get("toolRequest");
        if (toolRequest != null) {
            user = user + "\n\n工具返回：\n" + callTool(toolRequest);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("text", modelClient.generate(system, user));
        if (resolvedSkill != null) {
            body.put("skillKey", resolvedSkill.skillKey());
            body.put("skillVersion", resolvedSkill.skillVersion());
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

    private ResolvedSkill resolveSkill(AiTaskRequest request) {
        RequestScope scope = RequestScopeFilter.current();
        return skillCatalogService.resolve(scope, request);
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
        return objectMapper.convertValue(value, new com.fasterxml.jackson.core.type.TypeReference<>() {});
    }

    private String text(Object value, String fallback) {
        if (value == null || !StringUtils.hasText(String.valueOf(value))) {
            return fallback;
        }
        return String.valueOf(value);
    }
}
