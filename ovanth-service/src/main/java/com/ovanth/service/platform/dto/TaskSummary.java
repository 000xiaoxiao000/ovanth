package com.ovanth.service.platform.dto;

import java.time.OffsetDateTime;

/**
 * 任务列表项（设计 §8.1 / §13：空值输出 null 而非空串）。
 */
public record TaskSummary(
        String taskId,
        String applicationId,
        String intent,
        String sessionId,
        String skillKey,
        String skillVersion,
        String status,
        boolean aiGenerated,
        OffsetDateTime createdAt,
        OffsetDateTime confirmedAt) {
}
