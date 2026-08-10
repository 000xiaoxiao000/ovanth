package com.ovanth.service.file.dto;

/**
 * 文件元数据更新请求（设计 §8.2）。displayName 为空时表示不修改展示名。
 */
public record FileUpdateRequest(
        String displayName,
        String description,
        String tags,
        boolean enabled) {
}
