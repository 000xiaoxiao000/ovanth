package com.ovanth.service.capability.domain;

import java.time.OffsetDateTime;

/**
 * 能力版本（设计 §4.2.2 / §10.1）。不可变内容载体（instruction / tool_policy / flow_config），
 * 持有溯源信息（sourceType / sourceFileId / sourceDigest）。
 */
public record CapabilityVersion(
        Long id,
        String tenantId,
        Long skillId,
        String version,
        VersionStatus status,
        String instruction,
        String toolPolicy,
        String flowConfig,
        String changeNote,
        VersionSource sourceType,
        String sourceFileId,
        String sourceDigest,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        OffsetDateTime publishedAt) {

    public boolean isPublished() {
        return status == VersionStatus.PUBLISHED;
    }
}
