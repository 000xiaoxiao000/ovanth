package com.ovanth.service.capability.dto;

import com.ovanth.service.capability.domain.VersionSource;

/**
 * 能力版本保存请求（设计 §8.2 / §9.3 导入侧复用）。
 * {@code publish=true} 时保存后直接发布并更新 current_version_id。
 * 溯源字段（sourceType/sourceFileId/sourceDigest）由导入编排写入。
 */
public record CapabilityVersionUpsertRequest(
        String version,
        String instruction,
        String toolPolicy,
        String flowConfig,
        String changeNote,
        VersionSource sourceType,
        String sourceFileId,
        String sourceDigest,
        boolean publish) {
}
