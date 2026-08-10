package com.ovanth.service.file.service;

import com.ovanth.service.file.domain.AssetFile;
import com.ovanth.service.file.storage.StorageProvider;
import com.ovanth.service.file.storage.StorageProviderRegistry;
import com.ovanth.service.file.storage.StoredObject;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * 文件内容出口（设计 §6.3 / §10.1）：下载 / 文本读取 / 摘要，是**唯一**读取内容的服务。
 * 所有入口先按 {@code (tenantId, fileId)} 查到元数据，再用元数据里的 StorageRef 取内容——
 * 禁止任何「由 HTTP 参数直接拼路径」的通路（防越权的第一道闸）。
 */
@Service
public class FileContentService {

    private final AssetFileService assetFileService;
    private final StorageProviderRegistry storageRegistry;

    public FileContentService(AssetFileService assetFileService,
                              StorageProviderRegistry storageRegistry) {
        this.assetFileService = assetFileService;
        this.storageRegistry = storageRegistry;
    }

    public Resource asDownload(String tenantId, String fileId) {
        AssetFile file = assetFileService.findActiveOrThrow(tenantId, fileId);
        return provider(file).asResource(toStoredObject(file));
    }

    public String readText(String tenantId, String fileId) throws IOException {
        AssetFile file = assetFileService.findActiveOrThrow(tenantId, fileId);
        try (InputStream in = provider(file).open(toStoredObject(file))) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    public String digest(String tenantId, String fileId) {
        AssetFile file = assetFileService.findActiveOrThrow(tenantId, fileId);
        return file.storageRef() == null ? null : file.storageRef().checksumSha256();
    }

    /** 文件展示名（导入预览 fallback 名称用）。 */
    public String displayName(String tenantId, String fileId) {
        AssetFile file = assetFileService.findActiveOrThrow(tenantId, fileId);
        return file.displayName();
    }

    private StorageProvider provider(AssetFile file) {
        String storageType = file.storageRef() == null || !StringUtils.hasText(file.storageRef().storageType())
                ? "LOCAL"
                : file.storageRef().storageType();
        return storageRegistry.forType(storageType);
    }

    private StoredObject toStoredObject(AssetFile file) {
        return new StoredObject(
                file.storageRef() == null ? "LOCAL" : file.storageRef().storageType(),
                file.storageRef() == null ? "" : file.storageRef().relativePath(),
                file.sizeBytes(),
                file.storageRef() == null ? null : file.storageRef().checksumSha256());
    }
}
