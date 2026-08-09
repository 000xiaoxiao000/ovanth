package com.aiplatform.service.file;

import com.aiplatform.service.config.PlatformProperties;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Service
public class AiFileStorageService {

    private final Path rootDir;

    public AiFileStorageService(PlatformProperties platformProperties) {
        String configured = StringUtils.hasText(platformProperties.getFileStorageDir())
                ? platformProperties.getFileStorageDir().trim()
                : "./data/files";
        this.rootDir = Path.of(configured).toAbsolutePath().normalize();
    }

    public StoredFile store(String tenantId, MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("file is empty");
        }
        String fileId = UUID.randomUUID().toString().replace("-", "");
        String originalName = safeName(file.getOriginalFilename(), "file");
        Path tenantDir = rootDir.resolve(safeSegment(tenantId));
        Files.createDirectories(tenantDir);
        Path target = tenantDir.resolve(fileId + "_" + originalName);
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return new StoredFile(fileId, target.toString(), originalName);
    }

    public Path resolvePath(String storagePath) {
        return Path.of(storagePath);
    }

    public void delete(String storagePath) throws IOException {
        Files.deleteIfExists(resolvePath(storagePath));
    }

    private String safeSegment(String value) {
        if (!StringUtils.hasText(value)) {
            return "default";
        }
        return value.trim().replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private String safeName(String value, String fallback) {
        String name = StringUtils.hasText(value) ? value.trim() : fallback;
        name = name.replace('\\', '_').replace('/', '_');
        return name.isBlank() ? fallback : name;
    }

    public record StoredFile(String fileId, String storagePath, String originalName) {
    }
}
