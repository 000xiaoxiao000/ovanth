package com.ovanth.service.file.dto;

/**
 * 文件详情（设计 §8.2）。含存储坐标（storageType/relativePath，相对路径，非绝对路径）。
 */
public record FileDetail(
        FileSummary summary,
        String tenantId,
        String storageType,
        String relativePath) {
}
