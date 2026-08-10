package com.ovanth.service.capability.dto;

import com.ovanth.service.capability.domain.VersionSource;
import com.ovanth.service.capability.domain.VersionStatus;

import java.time.OffsetDateTime;

/**
 * 版本摘要（设计 §8.2）。含内容大字段（instruction/tool_policy/flow_config），
 * 用于详情与版本列表；{@code sourceFileMissing} 标记源文件已删除（弱引用，LEFT JOIN 不到）。
 */
public record CapabilityVersionSummary(
        String version,
        VersionStatus status,
        boolean current,
        String instruction,
        String toolPolicy,
        String flowConfig,
        VersionSource sourceType,
        String sourceFileId,
        boolean sourceFileMissing,
        OffsetDateTime createdAt,
        OffsetDateTime publishedAt) {
}
