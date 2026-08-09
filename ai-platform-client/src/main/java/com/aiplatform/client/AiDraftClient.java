package com.aiplatform.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * ai-platform thin client: submit tasks, fetch drafts, read task metadata and mark review decisions.
 * Caller applications use this artifact to communicate with the standalone platform over HTTP.
 */
@Component
public class AiDraftClient {

    private static final Logger log = LoggerFactory.getLogger(AiDraftClient.class);

    private final RestClient restClient;
    private final RestClient pingClient;
    private final ObjectMapper objectMapper;
    private final AiPlatformProperties properties;

    public AiDraftClient(AiPlatformProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = requestBuilder().build();
        this.pingClient = RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(createRequestFactory(Math.min(properties.getConnectTimeoutMs(), 2000), 3000))
                .build();
    }

    private SimpleClientHttpRequestFactory createRequestFactory(int connectTimeoutMs, int readTimeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        return factory;
    }

    /**
     * Probe ai-platform availability with a short timeout. Returns false when the platform is down
     * or unreachable so callers can use their own fallback path without blocking request threads.
     */
    public boolean ping() {
        try {
            JsonNode response = pingClient.get()
                    .uri("/actuator/health")
                    .retrieve()
                    .body(JsonNode.class);
            return response != null && "UP".equalsIgnoreCase(response.path("status").asText("DOWN"));
        } catch (Exception e) {
            log.debug("ai-platform health probe failed: {}", e.toString());
            return false;
        }
    }

    public RestClient.Builder requestBuilder() {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(createRequestFactory(properties.getConnectTimeoutMs(), properties.getReadTimeoutMs()));
        if (properties.getTenantId() != null && !properties.getTenantId().isBlank()) {
            builder.defaultHeader("X-Tenant-Id", properties.getTenantId());
        }
        if (properties.getUserId() != null && !properties.getUserId().isBlank()) {
            builder.defaultHeader("X-User-Id", properties.getUserId());
        }
        return builder;
    }

    public AiTaskSubmissionResponse submit(String applicationId, String intent, Map<String, Object> context) {
        return submit(applicationId, intent, null, context);
    }

    public AiTaskSubmissionResponse submit(String applicationId, String intent, String sessionId, Map<String, Object> context) {
        return submit(applicationId, intent, sessionId, null, null, context);
    }

    public AiTaskSubmissionResponse submit(String applicationId, String intent, String sessionId,
                                           String skillKey, String skillVersion,
                                           Map<String, Object> context) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("applicationId", applicationId);
        body.put("intent", intent);
        if (sessionId != null && !sessionId.isBlank()) {
            body.put("sessionId", sessionId);
        }
        if (skillKey != null && !skillKey.isBlank()) {
            body.put("skillKey", skillKey);
        }
        if (skillVersion != null && !skillVersion.isBlank()) {
            body.put("skillVersion", skillVersion);
        }
        body.put("context", context == null ? Map.of() : context);
        JsonNode response = restClient.post()
                .uri("/api/ai/tasks")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        String taskId = response == null ? null : response.path("taskId").asText(null);
        return new AiTaskSubmissionResponse(taskId);
    }

    public JsonNode execute(String applicationId, String intent, Map<String, Object> context) {
        return execute(applicationId, intent, null, null, context);
    }

    public JsonNode execute(String applicationId, String intent, String skillKey, String skillVersion,
                            Map<String, Object> context) {
        AiTaskSubmissionRequest request = new AiTaskSubmissionRequest(applicationId, intent, skillKey, skillVersion, context);
        return restClient.post()
                .uri("/api/ai/execute")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(JsonNode.class);
    }

    public JsonNode listSkills() {
        return restClient.get()
                .uri("/api/ai/skills")
                .retrieve()
                .body(JsonNode.class);
    }

    public JsonNode getSkill(String skillKey) {
        return getSkill(skillKey, null);
    }

    public JsonNode getSkill(String skillKey, String version) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/api/ai/skills/{skillKey}");
        if (version != null && !version.isBlank()) {
            builder.queryParam("version", version);
        }
        return restClient.get()
                .uri(builder.buildAndExpand(skillKey).toUriString())
                .retrieve()
                .body(JsonNode.class);
    }

    public JsonNode listSkillVersions(String skillKey) {
        return restClient.get()
                .uri("/api/ai/skills/{skillKey}/versions", skillKey)
                .retrieve()
                .body(JsonNode.class);
    }

    public JsonNode resolveSkill(String applicationId, String intent, String skillKey, String skillVersion) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/api/ai/skills/resolve")
                .queryParam("applicationId", applicationId);
        if (intent != null && !intent.isBlank()) {
            builder.queryParam("intent", intent);
        }
        if (skillKey != null && !skillKey.isBlank()) {
            builder.queryParam("skillKey", skillKey);
        }
        if (skillVersion != null && !skillVersion.isBlank()) {
            builder.queryParam("skillVersion", skillVersion);
        }
        return restClient.get().uri(builder.build(true).toUriString()).retrieve().body(JsonNode.class);
    }

    public AiTaskRecord getTask(String taskId) {
        JsonNode response = restClient.get()
                .uri("/api/ai/tasks/{taskId}", taskId)
                .retrieve()
                .body(JsonNode.class);
        return toTaskRecord(response);
    }

    public JsonNode getDraft(String taskId) {
        return restClient.get()
                .uri("/api/ai/tasks/{taskId}/draft", taskId)
                .retrieve()
                .body(JsonNode.class);
    }

    public void confirm(String taskId, boolean confirmed) {
        restClient.post()
                .uri("/api/ai/tasks/{taskId}/confirm", taskId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("confirmed", confirmed))
                .retrieve()
                .toBodilessEntity();
    }

    private AiTaskRecord toTaskRecord(JsonNode response) {
        if (response == null || response.isNull()) {
            return null;
        }
        String taskId = text(response, "taskId");
        String applicationId = text(response, "applicationId");
        String intent = text(response, "intent");
        String status = text(response, "status");
        String context = text(response, "context");
        String payload = text(response, "payload");
        String error = text(response, "error");
        String skillKey = text(response, "skillKey");
        String skillVersion = text(response, "skillVersion");
        boolean aiGenerated = response.path("aiGenerated").asBoolean(false);
        return new AiTaskRecord(taskId, applicationId, intent, status, context, payload, error, skillKey, skillVersion, aiGenerated);
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        String text = value.asText(null);
        return text == null || text.isBlank() ? null : text;
    }

    public record AiTaskRecord(String taskId, String applicationId, String intent, String status,
                               String context, String payload, String error, String skillKey,
                               String skillVersion, boolean aiGenerated) {
    }

    public record AiTaskSubmissionRequest(String applicationId, String intent, String skillKey, String skillVersion,
                                          Map<String, Object> context) {
    }

    public record AiTaskSubmissionResponse(String taskId) {
    }
}
