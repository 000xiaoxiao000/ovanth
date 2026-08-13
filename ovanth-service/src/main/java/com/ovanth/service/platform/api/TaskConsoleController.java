package com.ovanth.service.platform.api;

import com.ovanth.service.model.AiDraft;
import com.ovanth.service.model.AiDraftStatus;
import com.ovanth.service.platform.dto.AckResponse;
import com.ovanth.service.platform.dto.TaskDetail;
import com.ovanth.service.platform.dto.TaskSummary;
import com.ovanth.service.repository.AiDraftRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 任务/会话控制台 API（设计 §8.1，拆自 AiConsoleController，依赖 1）。
 * 返回 record（TaskSummary/TaskDetail），不再手拼 Map。
 */
@RestController
@RequestMapping("/api/console")
public class TaskConsoleController {

    private final AiDraftRepository repository;

    public TaskConsoleController(AiDraftRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/tasks")
    public List<TaskSummary> listTasks(@RequestParam(required = false) String status,
                                       @RequestParam(defaultValue = "50") int limit) {
        List<AiDraft> drafts = StringUtils.hasText(status)
                ? repository.findByStatus(status.trim().toUpperCase(), clamp(limit))
                : repository.listRecent(clamp(limit));
        return drafts.stream().map(TaskConsoleController::toSummary).toList();
    }

    @GetMapping("/tasks/{taskId}")
    public ResponseEntity<TaskDetail> getTask(@PathVariable String taskId) {
        return repository.findByTaskId(taskId)
                .map(d -> ResponseEntity.ok(toDetail(d)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/tasks/{taskId}/confirm")
    public ResponseEntity<AckResponse> confirm(@PathVariable String taskId, @RequestBody ConfirmBody body) {
        if (repository.findByTaskId(taskId).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        boolean confirmed = body == null || body.confirmed();
        repository.confirm(taskId, confirmed);
        return ResponseEntity.ok(AckResponse.of("confirmed").withTaskId(taskId).withConfirmed(confirmed));
    }

    /**
     * 按状态批量确认（DONE → CONFIRMED / DONE → REJECTED 等）。
     * 仅作用于当前租户；返回更新的行数。状态枚举非法时返回 400。
     */
    @PostMapping("/tasks/confirm-batch-by-status")
    public ResponseEntity<BatchConfirmResult> confirmBatchByStatus(@RequestBody BatchConfirmRequest body) {
        if (body == null || !StringUtils.hasText(body.currentStatus()) || !StringUtils.hasText(body.newStatus())) {
            return ResponseEntity.badRequest().build();
        }
        AiDraftStatus current;
        AiDraftStatus next;
        try {
            current = AiDraftStatus.valueOf(body.currentStatus().trim().toUpperCase());
            next = AiDraftStatus.valueOf(body.newStatus().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        }
        int updated = repository.confirmByStatus(current, next);
        return ResponseEntity.ok(new BatchConfirmResult(current.name(), next.name(), updated));
    }

    @GetMapping("/sessions/{sessionId}/tasks")
    public ResponseEntity<List<TaskSummary>> listSessionTasks(@PathVariable String sessionId,
                                                              @RequestParam(defaultValue = "50") int limit) {
        List<AiDraft> drafts = repository.findBySessionId(sessionId, clamp(limit));
        if (drafts.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(drafts.stream().map(TaskConsoleController::toSummary).toList());
    }

    private int clamp(int limit) {
        return Math.min(Math.max(limit, 1), 200);
    }

    private static TaskSummary toSummary(AiDraft d) {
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

    private static TaskDetail toDetail(AiDraft d) {
        return new TaskDetail(
                toSummary(d),
                d.getContext(),
                d.getPayload(),
                d.getError(),
                d.getUpdatedAt());
    }

    public record ConfirmBody(boolean confirmed) {
    }

    public record BatchConfirmRequest(String currentStatus, String newStatus) {
    }

    public record BatchConfirmResult(String currentStatus, String newStatus, int updated) {
    }
}
