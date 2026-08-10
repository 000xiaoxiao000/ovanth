package com.ovanth.service.file.storage;

/**
 * 存储坐标 + 落盘实测结果（设计 §6.1）。文件中心对外只认这三元组，永不暴露绝对路径。
 */
public record StoredObject(
        String storageType,
        String relativePath,
        long sizeBytes,
        String checksumSha256) {
}
