package com.aiplatform.service.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.aiplatform.service.config.AiProperties;
import com.aiplatform.service.config.PlatformProperties;
import com.aiplatform.service.config.ToolGatewayProperties;
import com.aiplatform.service.model.AiDraft;
import com.aiplatform.service.model.ModelProvider;
import com.aiplatform.service.repository.AiDraftRepository;
import com.aiplatform.service.security.RequestScopeFilter;
import com.aiplatform.service.service.ModelProviderService;
import com.aiplatform.service.skill.SkillBinding;
import com.aiplatform.service.skill.SkillCatalogService;
import com.aiplatform.service.skill.SkillDefinition;
import com.aiplatform.service.skill.SkillRepository;
import com.aiplatform.service.tool.ToolGatewayClient;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ai-platform management API. All endpoints require {@code X-Admin-Token}.
 * When no admin token is configured, localhost may bootstrap one runtime token.
 */
@RestController
@RequestMapping("/api/admin")
public class AiAdminController {

    public static final String ADMIN_TOKEN_HEADER = "X-Admin-Token";

    private final AiProperties aiProperties;
    private final PlatformProperties platformProperties;
    private final ToolGatewayProperties toolGatewayProperties;
    private final AiDraftRepository repository;
    private final ToolGatewayClient toolGatewayClient;
    private final ModelProviderService providerService;
    private final SkillCatalogService skillCatalogService;

    public AiAdminController(AiProperties aiProperties,
                             PlatformProperties platformProperties,
                             ToolGatewayProperties toolGatewayProperties,
                             AiDraftRepository repository,
                             ToolGatewayClient toolGatewayClient,
                             ModelProviderService providerService,
                             SkillCatalogService skillCatalogService) {
        this.aiProperties = aiProperties;
        this.platformProperties = platformProperties;
        this.toolGatewayProperties = toolGatewayProperties;
        this.repository = repository;
        this.toolGatewayClient = toolGatewayClient;
        this.providerService = providerService;
        this.skillCatalogService = skillCatalogService;
    }

    @PostMapping("/bootstrap-token")
    public ResponseEntity<Map<String, Object>> bootstrapToken(HttpServletRequest request) {
        if (platformProperties.hasAdminToken()) {
            return ResponseEntity.status(409).body(Map.of("error", "admin token already exists"));
        }
        if (!isLocalRequest(request)) {
            return ResponseEntity.status(403).body(Map.of("error", "admin token bootstrap is only allowed from localhost"));
        }
        String adminToken = platformProperties.generateRuntimeAdminToken();
        return ResponseEntity.ok(Map.of("adminToken", adminToken));
    }

    @GetMapping("/tasks")
    public ResponseEntity<List<Map<String, Object>>> listTasks(@RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String token,
                                                               @RequestParam(required = false) String status,
                                                               @RequestParam(defaultValue = "50") int limit) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        List<AiDraft> drafts = StringUtils.hasText(status)
                ? repository.findByStatus(status.trim().toUpperCase(), clamp(limit))
                : repository.listRecent(clamp(limit));
        return ResponseEntity.ok(drafts.stream().map(this::summary).toList());
    }

    @GetMapping("/tasks/{taskId}")
    public ResponseEntity<Map<String, Object>> getTask(@RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String token,
                                                       @PathVariable String taskId) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        return repository.findByTaskId(taskId)
                .map(d -> ResponseEntity.ok(detail(d)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/tasks/{taskId}/confirm")
    public ResponseEntity<Map<String, Object>> confirm(@RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String token,
                                                       @PathVariable String taskId,
                                                       @RequestBody ConfirmBody body) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        if (repository.findByTaskId(taskId).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        repository.confirm(taskId, body != null && body.confirmed());
        return ResponseEntity.ok(Map.of("taskId", taskId, "confirmed", body == null || body.confirmed()));
    }

    @GetMapping("/sessions/{sessionId}/tasks")
    public ResponseEntity<List<Map<String, Object>>> listSessionTasks(@RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String token,
                                                                      @PathVariable String sessionId,
                                                                      @RequestParam(defaultValue = "50") int limit) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        List<AiDraft> drafts = repository.findBySessionId(sessionId, clamp(limit));
        if (drafts.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(drafts.stream().map(this::summary).toList());
    }

    /** Read-only model and tool gateway configuration. The API key is never returned. */
    @GetMapping("/config")
    public ResponseEntity<Map<String, Object>> config(@RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String token) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("baseUrl", aiProperties.getBaseUrl());
        model.put("model", aiProperties.getModel());
        model.put("maxTokens", aiProperties.getMaxTokens());
        model.put("temperature", aiProperties.getTemperature());
        model.put("timeoutSeconds", aiProperties.getTimeoutSeconds());
        model.put("apiKeyConfigured", StringUtils.hasText(aiProperties.getApiKey()));

        Map<String, Object> tools = new LinkedHashMap<>();
        tools.put("baseUrl", toolGatewayProperties.getBaseUrl());
        tools.put("discoverable", true);
        JsonNode toolList = toolGatewayClient.listTools();
        tools.put("tools", toolList == null ? List.of() : toolList);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("toolGateway", tools);
        return ResponseEntity.ok(body);
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health(@RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String token) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "UP");
        body.put("apiKeyConfigured", StringUtils.hasText(aiProperties.getApiKey()));
        body.put("adminEnabled", StringUtils.hasText(platformProperties.getAdminToken()));
        return ResponseEntity.ok(body);
    }

    @GetMapping("/providers")
    public ResponseEntity<List<ModelProvider>> providers(@RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String token,
                                                         @RequestParam(required = false) String tenantId) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId)
                ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        return ResponseEntity.ok(providerService.list(scopeTenant));
    }

    @PostMapping("/providers")
    public ResponseEntity<Map<String, Object>> saveProvider(@RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String token,
                                                            @RequestParam(required = false) String tenantId,
                                                            @RequestBody ModelProviderService.ProviderCommand command) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId)
                ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        providerService.save(scopeTenant, command);
        return ResponseEntity.ok(Map.of("saved", true, "tenantId", scopeTenant));
    }

    @GetMapping("/skills")
    public ResponseEntity<List<Map<String, Object>>> skills(@RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String token,
                                                            @RequestParam(required = false) String tenantId) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId)
                ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        return ResponseEntity.ok(skillCatalogService.listSkills(scopeTenant).stream().map(this::skillSummary).toList());
    }

    @PostMapping("/skills")
    public ResponseEntity<Map<String, Object>> saveSkill(@RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String token,
                                                         @RequestParam(required = false) String tenantId,
                                                         @RequestBody SkillUpsertBody body) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId)
                ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        skillCatalogService.saveSkill(scopeTenant, new SkillRepository.SkillUpsertCommand(
                body.skillKey(), body.skillName(), body.skillType(), body.description(), body.instruction(),
                body.toolPolicy(), body.enabled(), body.defaultSkill(), body.version(), body.publishedAt()));
        return ResponseEntity.ok(Map.of("saved", true, "tenantId", scopeTenant, "skillKey", body.skillKey()));
    }

    @GetMapping("/skills/{skillKey}/versions")
    public ResponseEntity<List<Map<String, Object>>> skillVersions(@RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String token,
                                                                   @RequestParam(required = false) String tenantId,
                                                                   @PathVariable String skillKey) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId)
                ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        return ResponseEntity.ok(skillCatalogService.listSkillVersions(scopeTenant, skillKey).stream()
                .map(this::skillSummary).toList());
    }

    @PostMapping("/skills/{skillKey}/publish")
    public ResponseEntity<Map<String, Object>> publishSkill(@RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String token,
                                                            @RequestParam(required = false) String tenantId,
                                                            @PathVariable String skillKey,
                                                            @RequestBody PublishSkillBody body) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId)
                ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        skillCatalogService.publishSkill(scopeTenant, skillKey, body.version());
        return ResponseEntity.ok(Map.of("published", true, "tenantId", scopeTenant, "skillKey", skillKey, "version", body.version()));
    }

    @GetMapping("/skill-bindings")
    public ResponseEntity<List<Map<String, Object>>> skillBindings(@RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String token,
                                                                   @RequestParam(required = false) String tenantId,
                                                                   @RequestParam String applicationId) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId)
                ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        return ResponseEntity.ok(skillCatalogService.listBindings(scopeTenant, applicationId).stream()
                .map(this::bindingSummary).toList());
    }

    @PostMapping("/skill-bindings")
    public ResponseEntity<Map<String, Object>> saveSkillBinding(@RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String token,
                                                                @RequestParam(required = false) String tenantId,
                                                                @RequestBody SkillBindingBody body) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId)
                ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        skillCatalogService.saveBinding(scopeTenant, new SkillRepository.SkillBindingCommand(
                body.applicationId(), body.intent(), body.skillKey(), body.enabled(),
                body.defaultBinding(), body.bindConfig()));
        return ResponseEntity.ok(Map.of("saved", true, "tenantId", scopeTenant, "applicationId", body.applicationId()));
    }

    private boolean authorized(String token) {
        return StringUtils.hasText(platformProperties.getAdminToken())
                && StringUtils.hasText(token)
                && platformProperties.getAdminToken().equals(token.trim());
    }

    private boolean isLocalRequest(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        return "127.0.0.1".equals(remoteAddr)
                || "0:0:0:0:0:0:0:1".equals(remoteAddr)
                || "::1".equals(remoteAddr);
    }

    private int clamp(int limit) {
        return Math.min(Math.max(limit, 1), 200);
    }

    private Map<String, Object> summary(AiDraft d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("taskId", d.getTaskId());
        m.put("applicationId", d.getApplicationId());
        m.put("intent", d.getIntent());
        m.put("sessionId", d.getSessionId());
        m.put("skillKey", d.getSkillKey());
        m.put("skillVersion", d.getSkillVersion());
        m.put("status", d.getStatus().name());
        m.put("aiGenerated", d.isAiGenerated());
        m.put("createdAt", d.getCreatedAt() == null ? "" : d.getCreatedAt().toString());
        m.put("confirmedAt", d.getConfirmedAt() == null ? "" : d.getConfirmedAt().toString());
        return m;
    }

    private Map<String, Object> detail(AiDraft d) {
        Map<String, Object> m = summary(d);
        m.put("context", d.getContext());
        m.put("payload", d.getPayload());
        m.put("error", d.getError());
        m.put("updatedAt", d.getUpdatedAt() == null ? "" : d.getUpdatedAt().toString());
        return m;
    }

    private Map<String, Object> skillSummary(SkillDefinition s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("skillKey", s.skillKey());
        m.put("skillName", s.skillName());
        m.put("skillType", s.skillType());
        m.put("description", s.description());
        m.put("instruction", s.instruction());
        m.put("toolPolicy", s.toolPolicy());
        m.put("enabled", s.enabled());
        m.put("defaultSkill", s.defaultSkill());
        m.put("version", s.version());
        m.put("current", s.defaultSkill());
        m.put("publishedAt", s.publishedAt() == null ? "" : s.publishedAt().toString());
        return m;
    }

    private Map<String, Object> bindingSummary(SkillBinding binding) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("applicationId", binding.applicationId());
        m.put("intent", binding.intent());
        m.put("skillKey", binding.skillKey());
        m.put("enabled", binding.enabled());
        m.put("defaultBinding", binding.defaultBinding());
        m.put("bindConfig", binding.bindConfig());
        m.put("createdAt", binding.createdAt() == null ? "" : binding.createdAt().toString());
        return m;
    }

    public record ConfirmBody(boolean confirmed) {
    }

    public record SkillUpsertBody(String skillKey, String skillName, String skillType, String description,
                                  String instruction, String toolPolicy, boolean enabled, boolean defaultSkill,
                                  String version, java.time.OffsetDateTime publishedAt) {
    }

    public record SkillBindingBody(String applicationId, String intent, String skillKey, boolean enabled,
                                   boolean defaultBinding, String bindConfig) {
    }

    public record PublishSkillBody(String version) {
    }
}
