package com.aiplatform.service.file;

import com.aiplatform.service.model.AiFile;
import com.aiplatform.service.repository.AiFileRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

@Service
public class AiFileService {

    private final AiFileRepository repository;
    private final AiFileStorageService storageService;

    public AiFileService(AiFileRepository repository, AiFileStorageService storageService) {
        this.repository = repository;
        this.storageService = storageService;
    }

    public List<AiFile> list(String tenantId) {
        return repository.listFiles(scopeTenant(tenantId));
    }

    public Optional<AiFile> get(String tenantId, String fileId) {
        return repository.findByFileId(scopeTenant(tenantId), fileId);
    }

    public AiFile upload(String tenantId, MultipartFile file, String description, String tags, boolean enabled) throws IOException {
        String scopeTenant = scopeTenant(tenantId);
        AiFileStorageService.StoredFile stored = storageService.store(scopeTenant, file);
        String displayName = StringUtils.hasText(file.getOriginalFilename()) ? file.getOriginalFilename().trim() : stored.originalName();
        repository.insert(scopeTenant, new AiFileRepository.FileCommand(
                stored.fileId(),
                stored.originalName(),
                displayName,
                file.getContentType(),
                file.getSize(),
                stored.storagePath(),
                trimToNull(description),
                trimToNull(tags),
                enabled));
        return repository.findByFileId(scopeTenant, stored.fileId())
                .orElseThrow(() -> new IllegalStateException("file saved but not found: " + stored.fileId()));
    }

    public void update(String tenantId, String fileId, UpdateCommand command) {
        String scopeTenant = scopeTenant(tenantId);
        if (repository.findByFileId(scopeTenant, fileId).isEmpty()) {
            throw new IllegalArgumentException("file not found: " + fileId);
        }
        repository.update(scopeTenant, fileId, new AiFileRepository.UpdateCommand(
                trimToNull(command.displayName()),
                trimToNull(command.description()),
                trimToNull(command.tags()),
                command.enabled()));
    }

    public void delete(String tenantId, String fileId) throws IOException {
        String scopeTenant = scopeTenant(tenantId);
        AiFile file = repository.findByFileId(scopeTenant, fileId)
                .orElseThrow(() -> new IllegalArgumentException("file not found: " + fileId));
        storageService.delete(file.storagePath());
        repository.delete(scopeTenant, fileId);
    }

    public Path resolvePath(AiFile file) {
        return storageService.resolvePath(file.storagePath());
    }

    private String scopeTenant(String tenantId) {
        return StringUtils.hasText(tenantId) ? tenantId.trim() : "default";
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    public record UpdateCommand(String displayName, String description, String tags, boolean enabled) {
    }
}
