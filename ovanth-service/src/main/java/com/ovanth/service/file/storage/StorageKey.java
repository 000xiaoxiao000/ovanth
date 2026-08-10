package com.ovanth.service.file.storage;

/**
 * 写入请求坐标（设计 §6.1）。relativePath 由 Provider 依据自身规则生成，调用方不指定物理路径。
 */
public record StorageKey(String tenantId, String fileId, String originalName) {
}
