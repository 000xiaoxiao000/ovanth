package com.aiplatform.service.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.aiplatform.service.config.AiProperties;
import com.aiplatform.service.config.PlatformProperties;
import com.aiplatform.service.config.ToolGatewayProperties;
import com.aiplatform.service.model.AiDraft;
import com.aiplatform.service.model.AiFile;
import com.aiplatform.service.model.ModelProvider;
import com.aiplatform.service.file.AiFileService;
import com.aiplatform.service.file.AiFileSkillImportService;
import com.aiplatform.service.repository.AiDraftRepository;
import com.aiplatform.service.security.RequestScopeFilter;
import com.aiplatform.service.service.ModelProviderService;
import com.aiplatform.service.skill.SkillBinding;
import com.aiplatform.service.skill.SkillCatalogService;
import com.aiplatform.service.skill.SkillDefinition;
import com.aiplatform.service.skill.SkillRepository;
import com.aiplatform.service.tool.ToolGatewayClient;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.core.io.PathResource;
import org.springframework.core.io.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ai-platform console API. If {@code platform.console-token} is configured,
 * endpoints require the same value in {@code X-Console-Token}. Without a
 * configured token, the console remains open for local standalone use.
 */
@RestController
@RequestMapping("/api/console")
public class AiConsoleController {

    public static final String CONSOLE_TOKEN_HEADER = "X-Console-Token";

    private final AiProperties aiProperties;
    private final PlatformProperties platformProperties;
    private final ToolGatewayProperties toolGatewayProperties;
    private final AiDraftRepository repository;
    private final AiFileService fileService;
    private final AiFileSkillImportService fileSkillImportService;
    private final ToolGatewayClient toolGatewayClient;
    private final ModelProviderService providerService;
    private final SkillCatalogService skillCatalogService;

    public AiConsoleController(AiProperties aiProperties,
                             PlatformProperties platformProperties,
                             ToolGatewayProperties toolGatewayProperties,
                             AiDraftRepository repository,
                             AiFileService fileService,
                             AiFileSkillImportService fileSkillImportService,
                             ToolGatewayClient toolGatewayClient,
                             ModelProviderService providerService,
                             SkillCatalogService skillCatalogService) {
        this.aiProperties = aiProperties;
        this.platformProperties = platformProperties;
        this.toolGatewayProperties = toolGatewayProperties;
        this.repository = repository;
        this.fileService = fileService;
        this.fileSkillImportService = fileSkillImportService;
        this.toolGatewayClient = toolGatewayClient;
        this.providerService = providerService;
        this.skillCatalogService = skillCatalogService;
    }

    @GetMapping("/tasks")
    public ResponseEntity<List<Map<String, Object>>> listTasks(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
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
    public ResponseEntity<Map<String, Object>> getTask(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
                                                       @PathVariable String taskId) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        return repository.findByTaskId(taskId)
                .map(d -> ResponseEntity.ok(detail(d)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/tasks/{taskId}/confirm")
    public ResponseEntity<Map<String, Object>> confirm(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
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
    public ResponseEntity<List<Map<String, Object>>> listSessionTasks(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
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
    public ResponseEntity<Map<String, Object>> config(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token) {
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
    public ResponseEntity<Map<String, Object>> health(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "UP");
        body.put("apiKeyConfigured", StringUtils.hasText(aiProperties.getApiKey()));
        body.put("consoleTokenEnabled", StringUtils.hasText(platformProperties.getConsoleToken()));
        return ResponseEntity.ok(body);
    }

    @GetMapping("/providers")
    public ResponseEntity<List<ModelProvider>> providers(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
                                                         @RequestParam(required = false) String tenantId) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId)
                ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        return ResponseEntity.ok(providerService.list(scopeTenant));
    }

    @PostMapping("/providers")
    public ResponseEntity<Map<String, Object>> saveProvider(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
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
    public ResponseEntity<List<Map<String, Object>>> skills(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
                                                            @RequestParam(required = false) String tenantId) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId)
                ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        return ResponseEntity.ok(skillCatalogService.listSkills(scopeTenant).stream().map(this::skillSummary).toList());
    }

    @PostMapping("/skills")
    public ResponseEntity<Map<String, Object>> saveSkill(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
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
    public ResponseEntity<List<Map<String, Object>>> skillVersions(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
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
    public ResponseEntity<Map<String, Object>> publishSkill(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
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

    @PutMapping("/skills/{skillKey}/versions/{version}/enabled")
    public ResponseEntity<Map<String, Object>> setSkillEnabled(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
                                                               @RequestParam(required = false) String tenantId,
                                                               @PathVariable String skillKey,
                                                               @PathVariable String version,
                                                               @RequestBody SkillEnabledBody body) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId)
                ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        skillCatalogService.setSkillEnabled(scopeTenant, skillKey, version, body.enabled());
        return ResponseEntity.ok(Map.of("enabled", body.enabled(), "tenantId", scopeTenant, "skillKey", skillKey, "version", version));
    }

    @DeleteMapping("/skills/{skillKey}/versions/{version}")
    public ResponseEntity<Map<String, Object>> deleteSkillVersion(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
                                                                  @RequestParam(required = false) String tenantId,
                                                                  @PathVariable String skillKey,
                                                                  @PathVariable String version) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId)
                ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        skillCatalogService.deleteSkillVersion(scopeTenant, skillKey, version);
        return ResponseEntity.ok(Map.of("deleted", true, "tenantId", scopeTenant, "skillKey", skillKey, "version", version));
    }

    @GetMapping("/skill-bindings")
    public ResponseEntity<List<Map<String, Object>>> skillBindings(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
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
    public ResponseEntity<Map<String, Object>> saveSkillBinding(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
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

    @GetMapping("/files")
    public ResponseEntity<List<Map<String, Object>>> files(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
                                                           @RequestParam(required = false) String tenantId) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId) ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        return ResponseEntity.ok(fileService.list(scopeTenant).stream().map(this::fileSummary).toList());
    }

    @GetMapping("/files/{fileId}")
    public ResponseEntity<Map<String, Object>> file(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
                                                    @RequestParam(required = false) String tenantId,
                                                    @PathVariable String fileId) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId) ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        return fileService.get(scopeTenant, fileId)
                .map(file -> ResponseEntity.ok(fileDetail(file)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping(value = "/files", consumes = "multipart/form-data")
    public ResponseEntity<List<Map<String, Object>>> uploadFiles(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
                                                                 @RequestParam(required = false) String tenantId,
                                                                 @RequestPart("files") List<MultipartFile> files,
                                                                 @RequestParam(required = false) String description,
                                                                 @RequestParam(required = false) String tags) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId) ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        List<Map<String, Object>> saved = files.stream().map(file -> {
            try {
                return fileSummary(fileService.upload(scopeTenant, file, description, tags, true));
            } catch (Exception e) {
                throw new IllegalArgumentException("upload failed: " + file.getOriginalFilename(), e);
            }
        }).toList();
        return ResponseEntity.ok(saved);
    }

    @PutMapping("/files/{fileId}")
    public ResponseEntity<Map<String, Object>> updateFile(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
                                                          @RequestParam(required = false) String tenantId,
                                                          @PathVariable String fileId,
                                                          @RequestBody FileUpdateBody body) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId) ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        fileService.update(scopeTenant, fileId, new AiFileService.UpdateCommand(
                body.displayName(), body.description(), body.tags(), body.enabled()));
        return ResponseEntity.ok(Map.of("updated", true, "tenantId", scopeTenant, "fileId", fileId));
    }

    @DeleteMapping("/files/{fileId}")
    public ResponseEntity<Map<String, Object>> deleteFile(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
                                                          @RequestParam(required = false) String tenantId,
                                                          @PathVariable String fileId) throws java.io.IOException {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId) ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        fileService.delete(scopeTenant, fileId);
        return ResponseEntity.ok(Map.of("deleted", true, "tenantId", scopeTenant, "fileId", fileId));
    }

    @GetMapping("/files/{fileId}/download")
    public ResponseEntity<Resource> downloadFile(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
                                                 @RequestParam(required = false) String tenantId,
                                                 @PathVariable String fileId) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId) ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        AiFile file = fileService.get(scopeTenant, fileId)
                .orElseThrow(() -> new IllegalArgumentException("file not found: " + fileId));
        Resource resource = new PathResource(fileService.resolvePath(file));
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"" + safeHeader(file.displayName()) + "\"")
                .header("X-File-Id", file.fileId())
                .header("X-File-Name", file.displayName())
                .header("X-Content-Type", StringUtils.hasText(file.contentType()) ? file.contentType() : "application/octet-stream")
                .body(resource);
    }

    @GetMapping("/files/{fileId}/skill-preview")
    public ResponseEntity<Map<String, Object>> previewSkillImport(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
                                                                 @RequestParam(required = false) String tenantId,
                                                                 @PathVariable String fileId) throws java.io.IOException {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId) ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        AiFileSkillImportService.PreviewResult preview = fileSkillImportService.preview(scopeTenant, fileId);
        return ResponseEntity.ok(Map.of(
                "fileId", preview.fileId(),
                "fileName", preview.fileName(),
                "items", preview.items()));
    }

    @PostMapping("/files/{fileId}/skill-import")
    public ResponseEntity<Map<String, Object>> importSkills(@RequestHeader(value = CONSOLE_TOKEN_HEADER, required = false) String token,
                                                            @RequestParam(required = false) String tenantId,
                                                            @PathVariable String fileId,
                                                            @RequestBody SkillImportBody body) {
        if (!authorized(token)) {
            return ResponseEntity.status(403).build();
        }
        String scopeTenant = StringUtils.hasText(tenantId) ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        AiFileSkillImportService.ImportResult result = fileSkillImportService.importSelected(scopeTenant, fileId, body.items());
        return ResponseEntity.ok(Map.of(
                "imported", result.importedCount(),
                "fileId", result.fileId(),
                "items", result.items()));
    }

    private boolean authorized(String token) {
        if (!StringUtils.hasText(platformProperties.getConsoleToken())) {
            return true;
        }
        return StringUtils.hasText(token) && platformProperties.getConsoleToken().equals(token.trim());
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

    private Map<String, Object> fileSummary(AiFile file) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fileId", file.fileId());
        m.put("originalName", file.originalName());
        m.put("displayName", file.displayName());
        m.put("contentType", file.contentType());
        m.put("sizeBytes", file.sizeBytes());
        m.put("description", file.description());
        m.put("tags", file.tags());
        m.put("enabled", file.enabled());
        m.put("createdAt", file.createdAt() == null ? "" : file.createdAt().toString());
        m.put("updatedAt", file.updatedAt() == null ? "" : file.updatedAt().toString());
        m.put("uploadedAt", file.uploadedAt() == null ? "" : file.uploadedAt().toString());
        return m;
    }

    private Map<String, Object> fileDetail(AiFile file) {
        Map<String, Object> m = fileSummary(file);
        m.put("tenantId", file.tenantId());
        m.put("storagePath", file.storagePath());
        return m;
    }

    private String safeHeader(String value) {
        if (!StringUtils.hasText(value)) {
            return "file";
        }
        return value.replace("\\", "_").replace("\"", "'").replace("\n", "_").replace("\r", "_");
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

    public record SkillEnabledBody(boolean enabled) {
    }

    public record FileUpdateBody(String displayName, String description, String tags, boolean enabled) {
    }

    public record SkillImportBody(List<AiFileSkillImportService.ImportCommand> items) {
    }
}
