package com.ovanth.service.api;

import com.ovanth.service.agent.AgentRunner;
import com.ovanth.service.model.AiDraft;
import com.ovanth.service.model.AiTaskRequest;
import com.ovanth.service.model.AiTaskResponse;
import com.ovanth.service.model.ConfirmDraftRequest;
import com.ovanth.service.platform.dto.TaskDetail;
import com.ovanth.service.platform.dto.TaskSummary;
import com.ovanth.service.repository.AiDraftRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * AI 任务 API（保持既有行为；返回值统一为 record，消灭手拼 Map）。
 */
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
    public AiTaskResponse submit(@RequestBody AiTaskRequest request,
                                @RequestHeader(value = "X-Application-Token", required = false) String token) {
        return new AiTaskResponse(agentRunner.submit(request, token));
    }

    @GetMapping("/{taskId}")
    public ResponseEntity<AiDraft> getTask(@PathVariable String taskId) {
        return repository.findByTaskId(taskId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/{taskId}/draft")
    public ResponseEntity<TaskDetail> getDraft(@PathVariable String taskId) {
        return repository.findByTaskId(taskId)
                .map(TaskDetailMapper::toDetail)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/{taskId}/confirm")
    public ResponseEntity<ConfirmResult> confirm(@PathVariable String taskId,
                                                 @RequestBody ConfirmDraftRequest request) {
        if (repository.findByTaskId(taskId).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        repository.confirm(taskId, request.isConfirmed());
        return ResponseEntity.ok(new ConfirmResult(taskId, request.isConfirmed()));
    }

    @GetMapping("/sessions/{sessionId}/tasks")
    public ResponseEntity<List<TaskSummary>> listSessionTasks(@PathVariable String sessionId,
                                                              @RequestParam(defaultValue = "20") int limit) {
        List<AiDraft> drafts = repository.findBySessionId(sessionId, Math.min(Math.max(limit, 1), 100));
        if (drafts.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(drafts.stream().map(TaskDetailMapper::toSummary).toList());
    }

    public record ConfirmResult(String taskId, boolean confirmed) {
    }

    /** 与 TaskConsoleController 共用的 AiDraft → record 映射。 */
    static final class TaskDetailMapper {
        private TaskDetailMapper() {
        }

        static TaskSummary toSummary(AiDraft d) {
            return new TaskSummary(
                    d.getTaskId(),
                    d.getApplicationId(),
                    d.getIntent(),
                    d.getSessionId(),
                    d.getSkillKey(),
                    d.getSkillVersion(),
                    d.getStatus().name(),
                    d.isAiGenerated(),
                    d.getCreatedAt(),
                    d.getConfirmedAt());
        }

        static TaskDetail toDetail(AiDraft d) {
            return new TaskDetail(
                    toSummary(d),
                    d.getContext(),
                    d.getPayload(),
                    d.getError(),
                    d.getUpdatedAt());
        }
    }
}
