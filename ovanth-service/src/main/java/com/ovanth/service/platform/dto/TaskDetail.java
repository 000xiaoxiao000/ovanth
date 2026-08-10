package com.ovanth.service.platform.dto;

import java.time.OffsetDateTime;

/**
 * 任务详情（设计 §8.1）：Summary + context/payload/error。
 */
public record TaskDetail(
        TaskSummary summary,
        Object context,
        Object payload,
        String error,
        OffsetDateTime updatedAt) {
}
