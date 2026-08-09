package com.aiplatform.service.api;

import com.aiplatform.service.agent.AgentRunner;
import com.aiplatform.service.model.AiDraft;
import com.aiplatform.service.model.AiTaskRequest;
import com.aiplatform.service.model.AiTaskResponse;
import com.aiplatform.service.model.ConfirmDraftRequest;
import com.aiplatform.service.repository.AiDraftRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ai/tasks")
public class AiTaskController {

    private final AgentRunner agentRunner;
    private final AiDraftRepository repository;

    public AiTaskController(AgentRunner agentRunner, AiDraftRepository repository) {
        this.agentRunner = agentRunner;
        this.repository = repository;
    }

    @PostMapping
    public AiTaskResponse submit(@RequestBody AiTaskRequest request) {
        return new AiTaskResponse(agentRunner.submit(request));
    }

    @GetMapping("/{taskId}")
    public ResponseEntity<AiDraft> getTask(@PathVariable String taskId) {
        return repository.findByTaskId(taskId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/{taskId}/draft")
    public ResponseEntity<Map<String, Object>> getDraft(@PathVariable String taskId) {
        return repository.findByTaskId(taskId)
                .map(draft -> ResponseEntity.ok(Map.<String, Object>of(
                        "taskId", draft.getTaskId(),
                        "status", draft.getStatus().name(),
                        "skillKey", draft.getSkillKey() == null ? "" : draft.getSkillKey(),
                        "skillVersion", draft.getSkillVersion() == null ? "" : draft.getSkillVersion(),
                        "payload", draft.getPayload() == null ? "{}" : draft.getPayload(),
                        "error", draft.getError() == null ? "" : draft.getError(),
                        "aiGenerated", draft.isAiGenerated())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/{taskId}/confirm")
    public ResponseEntity<Map<String, Object>> confirm(@PathVariable String taskId, @RequestBody ConfirmDraftRequest request) {
        if (repository.findByTaskId(taskId).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        repository.confirm(taskId, request.isConfirmed());
        return ResponseEntity.ok(Map.of("taskId", taskId, "confirmed", request.isConfirmed()));
    }

    @GetMapping("/sessions/{sessionId}/tasks")
    public ResponseEntity<List<Map<String, Object>>> listSessionTasks(@PathVariable String sessionId,
                                                                      @RequestParam(defaultValue = "20") int limit) {
        List<AiDraft> drafts = repository.findBySessionId(sessionId, Math.min(Math.max(limit, 1), 100));
        if (drafts.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        List<Map<String, Object>> body = drafts.stream()
                .map(d -> {
                    Map<String, Object> item = new java.util.LinkedHashMap<>();
                    item.put("taskId", d.getTaskId());
                    item.put("applicationId", d.getApplicationId());
                    item.put("intent", d.getIntent());
                    item.put("skillKey", d.getSkillKey() == null ? "" : d.getSkillKey());
                    item.put("skillVersion", d.getSkillVersion() == null ? "" : d.getSkillVersion());
                    item.put("status", d.getStatus().name());
                    item.put("aiGenerated", d.isAiGenerated());
                    item.put("createdAt", d.getCreatedAt() == null ? "" : d.getCreatedAt().toString());
                    item.put("confirmedAt", d.getConfirmedAt() == null ? "" : d.getConfirmedAt().toString());
                    return item;
                })
                .toList();
        return ResponseEntity.ok(body);
    }
}
