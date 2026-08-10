package com.ovanth.service.file.service;

import com.ovanth.service.file.domain.AssetFile;
import com.ovanth.service.file.domain.FileStatus;
import com.ovanth.service.file.domain.StorageRef;
import com.ovanth.service.file.domain.exception.FileNotFoundException;
import com.ovanth.service.file.dto.FileDetail;
import com.ovanth.service.file.dto.FileSummary;
import com.ovanth.service.file.dto.FileUpdateRequest;
import com.ovanth.service.file.repository.AssetFileRepository;
import com.ovanth.service.file.storage.StorageKey;
import com.ovanth.service.file.storage.StorageProperties;
import com.ovanth.service.file.storage.StorageProvider;
import com.ovanth.service.file.storage.StorageProviderRegistry;
import com.ovanth.service.file.storage.StoredObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 文件元数据 CRUD + 两阶段落库编排（设计 §9.2）。
 *
 * <p>上传（先库后盘，与旧实现相反）：</p>
 * <pre>
 * 1. 生成 fileId
 * 2. [TX] INSERT ai_file (status='PENDING', size_bytes=0)          -- 提交
 * 3. StorageProvider.put(...) → StoredObject(实测 size + sha256)
 * 4. [TX] UPDATE ai_file SET status='ACTIVE', ...                  -- 提交
 *    失败 → 补偿：StorageProvider.delete(...) + DELETE ai_file 行
 * 3 失败 → 补偿：DELETE ai_file 行
 * </pre>
 *
 * <p>即使补偿也失败，残留的是一条 PENDING 行（不可见、无内容），而不是一个无人认领的磁盘文件。</p>
 */
@Service
public class AssetFileService {

    private static final Logger log = LoggerFactory.getLogger(AssetFileService.class);

    private static final Pattern SIZE_PATTERN = Pattern.compile("(?i)^(\\d+)\\s*([kmgt]?b)?$");

    private final AssetFileRepository repository;
    private final StorageProviderRegistry storageRegistry;
    private final StorageProperties storageProperties;

    public AssetFileService(AssetFileRepository repository,
                            StorageProviderRegistry storageRegistry,
                            StorageProperties storageProperties) {
        this.repository = repository;
        this.storageRegistry = storageRegistry;
        this.storageProperties = storageProperties;
    }

    public List<FileSummary> list(String tenantId) {
        return repository.listActive(tenantId).stream().map(this::toSummary).toList();
    }

    public FileDetail detail(String tenantId, String fileId) {
        AssetFile file = findActiveOrThrow(tenantId, fileId);
        return new FileDetail(
                toSummary(file),
                file.tenantId(),
                file.storageRef() == null ? null : file.storageRef().storageType(),
                file.storageRef() == null ? null : file.storageRef().relativePath());
    }

    public FileSummary upload(String tenantId, MultipartFile file, FileUpdateRequest meta) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("file is empty");
        }
        long maxBytes = parseMaxFileSize();
        if (maxBytes > 0 && file.getSize() > maxBytes) {
            throw new IllegalArgumentException("file exceeds max size: " + storageProperties.getMaxFileSize());
        }
        checkContentType(file.getContentType());

        String scopeTenant = tenantId == null || tenantId.isBlank() ? "default" : tenantId.trim();
        String fileId = UUID.randomUUID().toString().replace("-", "");
        String originalName = safeName(file.getOriginalFilename(), "file");
        String displayName = StringUtils.hasText(meta != null ? meta.displayName() : null)
                ? meta.displayName().trim()
                : (StringUtils.hasText(file.getOriginalFilename()) ? file.getOriginalFilename().trim() : originalName);

        // 第一步：PENDING 行（先库后盘）
        repository.insertPending(scopeTenant, new AssetFile(
                null, scopeTenant, fileId, originalName, displayName,
                file.getContentType(), 0L, FileStatus.PENDING, null,
                trimToNull(meta != null ? meta.description() : null),
                trimToNull(meta != null ? meta.tags() : null),
                meta == null || meta.enabled(),
                null, null));

        StoredObject stored;
        try (InputStream in = file.getInputStream()) {
            StorageProvider provider = storageRegistry.defaultProvider();
            StorageKey key = new StorageKey(scopeTenant, fileId, originalName);
            stored = provider.put(key, in, file.getContentType());
        } catch (IOException e) {
            log.warn("storage put failed for file {}: {}", fileId, e.toString());
            compensatePending(scopeTenant, fileId, null);
            throw new IllegalArgumentException("storage write failed: " + e.getMessage(), e);
        }

        // 第二步：写盘成功后标记 ACTIVE
        try {
            repository.markActive(scopeTenant, fileId,
                    new StorageRef(stored.storageType(), stored.relativePath(), stored.checksumSha256()),
                    stored.sizeBytes());
        } catch (RuntimeException e) {
            log.warn("markActive failed for file {}: {}", fileId, e.toString());
            compensatePending(scopeTenant, fileId, stored);
            throw new IllegalArgumentException("file activation failed: " + e.getMessage(), e);
        }
        return repository.findActive(scopeTenant, fileId)
                .map(this::toSummary)
                .orElseThrow(() -> new IllegalStateException("file saved but not found: " + fileId));
    }

    public void update(String tenantId, String fileId, FileUpdateRequest req) {
        findActiveOrThrow(tenantId, fileId);
        repository.updateMeta(tenantId, fileId, req == null ? new FileUpdateRequest(null, null, null, true) : req);
    }

    public void delete(String tenantId, String fileId) {
        AssetFile file = findActiveOrThrow(tenantId, fileId);
        // 1. 标记 DELETED（用户视角已删除）
        repository.markDeleted(tenantId, fileId);
        // 2. 物理删除，幂等；失败仅告警，不阻塞业务
        if (file.storageRef() != null && StringUtils.hasText(file.storageRef().relativePath())) {
            try {
                StorageProvider provider = storageRegistry.forType(file.storageRef().storageType());
                provider.delete(new StoredObject(
                        file.storageRef().storageType(),
                        file.storageRef().relativePath(),
                        file.sizeBytes(),
                        file.storageRef().checksumSha256()));
            } catch (Exception e) {
                log.warn("storage delete failed for file {} (non-blocking): {}", fileId, e.toString());
            }
        }
        // 3. 清理行
        repository.purge(tenantId, fileId);
    }

    /** 取 ACTIVE 元数据；不存在/非本租户抛 FileNotFoundException（防止跨租户触碰磁盘）。 */
    public AssetFile findActiveOrThrow(String tenantId, String fileId) {
        return repository.findActive(tenantId, fileId)
                .orElseThrow(() -> new FileNotFoundException("file not found: " + fileId));
    }

    private void compensatePending(String tenantId, String fileId, StoredObject stored) {
        if (stored != null) {
            try {
                StorageProvider provider = storageRegistry.forType(stored.storageType());
                provider.delete(stored);
            } catch (Exception e) {
                log.warn("compensation storage delete failed for file {}: {}", fileId, e.toString());
            }
        }
        try {
            repository.purge(tenantId, fileId);
        } catch (RuntimeException e) {
            log.warn("compensation purge failed for file {}: {}", fileId, e.toString());
        }
    }

    private void checkContentType(String contentType) {
        String allowed = storageProperties.getAllowedContentTypes();
        if (!StringUtils.hasText(allowed) || !StringUtils.hasText(contentType)) {
            return;
        }
        String trimmed = contentType.trim();
        for (String item : allowed.split(",")) {
            if (item.trim().equalsIgnoreCase(trimmed)) {
                return;
            }
        }
        throw new IllegalArgumentException("content type not allowed: " + trimmed);
    }

    private long parseMaxFileSize() {
        String value = StringUtils.hasText(storageProperties.getMaxFileSize())
                ? storageProperties.getMaxFileSize().trim() : "20MB";
        Matcher matcher = SIZE_PATTERN.matcher(value);
        if (!matcher.matches()) {
            return 20L * 1024 * 1024;
        }
        long number = Long.parseLong(matcher.group(1));
        String unit = matcher.group(2) == null ? "B" : matcher.group(2).toUpperCase();
        return switch (unit) {
            case "KB" -> number * 1024;
            case "MB" -> number * 1024 * 1024;
            case "GB" -> number * 1024 * 1024 * 1024;
            case "TB" -> number * 1024L * 1024 * 1024 * 1024;
            default -> number;
        };
    }

    private FileSummary toSummary(AssetFile f) {
        return new FileSummary(
                f.fileId(),
                f.originalName(),
                f.displayName(),
                f.contentType(),
                f.sizeBytes(),
                f.storageRef() == null ? null : f.storageRef().checksumSha256(),
                f.description(),
                f.tags(),
                f.enabled(),
                f.createdAt() == null ? OffsetDateTime.now() : f.createdAt(),
                f.updatedAt());
    }

    private String safeName(String value, String fallback) {
        String name = StringUtils.hasText(value) ? value.trim() : fallback;
        name = name.replace('\\', '_').replace('/', '_');
        return name.isBlank() ? fallback : name;
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
