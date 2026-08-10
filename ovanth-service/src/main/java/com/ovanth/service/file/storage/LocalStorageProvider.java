package com.ovanth.service.file.storage;

import com.ovanth.service.config.PlatformProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;

/**
 * 本地文件存储实现（设计 §6.2 / §11.3）。同时承担两种类型：
 * <ul>
 *   <li>{@code LOCAL}：新数据，root + relativePath，强制归属校验（修复 P3 越界读取）</li>
 *   <li>{@code LOCAL_ABS}：历史数据，relativePath 实为绝对路径，不做 root 归属校验</li>
 * </ul>
 *
 * <p>路径生成规则（LOCAL）：{@code {safe(tenantId)}/{yyyyMM}/{fileId}{ext}}。
 * 用 fileId 而非原始文件名做主体，规避非法字符与重名；原始文件名只存 DB。</p>
 */
@Component
public class LocalStorageProvider implements StorageProvider {

    private static final Logger log = LoggerFactory.getLogger(LocalStorageProvider.class);

    static final String LOCAL = "LOCAL";
    static final String LOCAL_ABS = "LOCAL_ABS";

    private final Path root;

    public LocalStorageProvider(PlatformProperties platformProperties) {
        String configured = StringUtils.hasText(platformProperties.getFileStorageDir())
                ? platformProperties.getFileStorageDir().trim()
                : "./data/files";
        this.root = Path.of(configured).toAbsolutePath().normalize();
    }

    public Path root() {
        return root;
    }

    @Override
    public String type() {
        return LOCAL;
    }

    @Override
    public StoredObject put(StorageKey key, InputStream in, String contentType) throws IOException {
        if (key == null || in == null) {
            throw new IllegalArgumentException("storage key and input stream are required");
        }
        String tenantDir = safeSegment(key.tenantId());
        String monthDir = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMM"));
        String ext = extensionOf(key.originalName());
        String relative = tenantDir + "/" + monthDir + "/" + safeSegment(key.fileId()) + ext;
        Path target = resolveSafely(new StoredObject(LOCAL, relative, 0, null));
        Files.createDirectories(target.getParent());
        DigestingStream digesting = new DigestingStream(in);
        try {
            Files.copy(digesting, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            digesting.close();
        }
        return new StoredObject(LOCAL, relative, digesting.bytesWritten(), digesting.hexDigest());
    }

    @Override
    public InputStream open(StoredObject ref) throws IOException {
        Path target = resolveSafely(ref);
        if (!Files.exists(target)) {
            throw new IOException("stored object not found: " + ref.relativePath());
        }
        return Files.newInputStream(target);
    }

    @Override
    public Resource asResource(StoredObject ref) {
        return new FileSystemResource(resolveSafely(ref));
    }

    @Override
    public void delete(StoredObject ref) throws IOException {
        Path target = resolveSafely(ref);
        Files.deleteIfExists(target);
        deleteEmptyParents(target.getParent());
    }

    @Override
    public boolean exists(StoredObject ref) {
        return Files.exists(resolveSafely(ref));
    }

    /**
     * 路径安全解析（设计 §6.2）：normalize + 归属校验。
     * LOCAL 强制落在 root 之下；LOCAL_ABS 视为历史绝对路径直接使用。
     */
    private Path resolveSafely(StoredObject ref) {
        if (ref == null || !StringUtils.hasText(ref.relativePath())) {
            throw new IllegalArgumentException("stored object relativePath is required");
        }
        Path base;
        boolean enforceRoot;
        switch (ref.storageType() == null ? LOCAL : ref.storageType()) {
            case LOCAL -> {
                base = root;
                enforceRoot = true;
            }
            case LOCAL_ABS -> {
                base = null;
                enforceRoot = false;
            }
            default -> throw new IllegalArgumentException("unsupported storage type: " + ref.storageType());
        }
        Path target = (base == null ? Path.of(ref.relativePath()) : base.resolve(ref.relativePath()))
                .toAbsolutePath()
                .normalize();
        if (enforceRoot && !target.startsWith(root)) {
            throw new SecurityException("path escapes storage root: " + ref.relativePath());
        }
        return target;
    }

    private void deleteEmptyParents(Path start) {
        Path current = start;
        while (current != null && !current.equals(root) && Files.isDirectory(current)) {
            try {
                try (var stream = Files.list(current)) {
                    if (stream.findAny().isPresent()) {
                        return;
                    }
                }
                Files.deleteIfExists(current);
            } catch (IOException e) {
                log.debug("skip removing directory {}: {}", current, e.toString());
                return;
            }
            current = current.getParent();
        }
    }

    private String extensionOf(String originalName) {
        if (!StringUtils.hasText(originalName)) {
            return "";
        }
        String name = originalName.trim();
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        String ext = name.substring(dot).toLowerCase();
        return ext.matches("\\.[a-z0-9]{1,10}") ? ext : "";
    }

    private String safeSegment(String value) {
        if (!StringUtils.hasText(value)) {
            return "default";
        }
        String cleaned = value.trim().replaceAll("[^a-zA-Z0-9._-]", "_");
        return cleaned.isBlank() ? "default" : cleaned;
    }

    /** 流式计算 sha256 与实际字节数（修复 P12：size 字段不再信任上传声明）。 */
    static final class DigestingStream extends InputStream {
        private final InputStream delegate;
        private final MessageDigest digest;
        private long bytesWritten;

        DigestingStream(InputStream delegate) {
            this.delegate = delegate;
            try {
                this.digest = MessageDigest.getInstance("SHA-256");
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException("SHA-256 not available", e);
            }
        }

        @Override
        public int read() throws IOException {
            int value = delegate.read();
            if (value >= 0) {
                digest.update((byte) value);
                bytesWritten++;
            }
            return value;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            int count = delegate.read(b, off, len);
            if (count > 0) {
                digest.update(b, off, count);
                bytesWritten += count;
            }
            return count;
        }

        @Override
        public void close() throws IOException {
            delegate.close();
        }

        long bytesWritten() {
            return bytesWritten;
        }

        String hexDigest() {
            return HexFormat.of().formatHex(digest.digest());
        }
    }
}
