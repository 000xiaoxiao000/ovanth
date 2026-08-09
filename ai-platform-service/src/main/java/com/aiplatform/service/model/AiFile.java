package com.aiplatform.service.model;

import java.time.OffsetDateTime;

public record AiFile(
        long id,
        String tenantId,
        String fileId,
        String originalName,
        String displayName,
        String contentType,
        long sizeBytes,
        String storagePath,
        String description,
        String tags,
        boolean enabled,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        OffsetDateTime uploadedAt) {
}
