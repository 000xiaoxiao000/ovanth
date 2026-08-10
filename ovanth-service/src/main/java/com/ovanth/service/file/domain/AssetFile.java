package com.ovanth.service.file.domain;

import java.time.OffsetDateTime;

/**
 * 文件元数据（设计 §4.2.4 / §10.1）。注意 {@code originalName} 不可变、{@code displayName} 可编辑。
 * {@code sizeBytes} / {@code checksumSha256} 均来自落盘实测，不信任上传声明值（修复 P12）。
 */
public record AssetFile(
        Long id,
        String tenantId,
        String fileId,
        String originalName,
        String displayName,
        String contentType,
        long sizeBytes,
        FileStatus status,
        StorageRef storageRef,
        String description,
        String tags,
        boolean enabled,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public boolean isActive() {
        return status == FileStatus.ACTIVE;
    }
}
