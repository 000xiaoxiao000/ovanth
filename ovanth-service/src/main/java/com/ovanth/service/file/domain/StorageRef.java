package com.ovanth.service.file.domain;

/**
 * 存储坐标（设计 §3.2 / §6.1）。文件中心对外只认 {@code (storageType, relativePath, checksumSha256)}
 * 三元组，永不暴露绝对路径。与 {@code com.ovanth.service.file.storage.StoredObject} 的区别：
 * StoredObject 是 Provider 落盘后的实测结果（含 sizeBytes），StorageRef 是元数据中持久化的引用。
 */
public record StorageRef(String storageType, String relativePath, String checksumSha256) {
}
