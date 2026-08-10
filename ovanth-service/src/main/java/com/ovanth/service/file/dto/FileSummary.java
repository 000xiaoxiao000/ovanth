package com.ovanth.service.file.dto;

import java.time.OffsetDateTime;

/**
 * 文件列表项（设计 §8.2 约定：Summary 不含大字段）。跨 console 与 /api 复用。
 */
public record FileSummary(
        String fileId,
        String originalName,
        String displayName,
        String contentType,
        long sizeBytes,
        String checksumSha256,
        String description,
        String tags,
        boolean enabled,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {
}
