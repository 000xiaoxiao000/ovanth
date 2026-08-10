package com.ovanth.service.file.api;

import com.ovanth.service.file.domain.AssetFile;
import com.ovanth.service.file.dto.FileDetail;
import com.ovanth.service.file.dto.FileSummary;
import com.ovanth.service.file.dto.FileUpdateRequest;
import com.ovanth.service.file.service.AssetFileService;
import com.ovanth.service.file.service.FileContentService;
import com.ovanth.service.platform.dto.AckResponse;
import com.ovanth.service.platform.tenant.TenantContext;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 文件控制台 API（设计 §8.1，拆自 AiConsoleController，依赖 2）。
 * 下载/内容一律经 FileContentService（唯一内容出口，先查元数据再取内容，防越权）。
 */
@RestController
@RequestMapping("/api/console/files")
public class FileConsoleController {

    private final AssetFileService assetFileService;
    private final FileContentService fileContentService;

    public FileConsoleController(AssetFileService assetFileService, FileContentService fileContentService) {
        this.assetFileService = assetFileService;
        this.fileContentService = fileContentService;
    }

    @GetMapping
    public List<FileSummary> list() {
        return assetFileService.list(TenantContext.currentTenant());
    }

    @GetMapping("/{fileId}")
    public FileDetail detail(@PathVariable String fileId) {
        return assetFileService.detail(TenantContext.currentTenant(), fileId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public List<FileSummary> upload(@RequestPart("files") List<MultipartFile> files,
                                    @RequestParam(required = false) String description,
                                    @RequestParam(required = false) String tags) {
        String tenantId = TenantContext.currentTenant();
        return files.stream()
                .map(file -> assetFileService.upload(tenantId, file,
                        new FileUpdateRequest(null, description, tags, true)))
                .toList();
    }

    @PutMapping("/{fileId}")
    public AckResponse update(@PathVariable String fileId, @RequestBody FileUpdateRequest req) {
        assetFileService.update(TenantContext.currentTenant(), fileId, req);
        return AckResponse.of("updated").withFileId(fileId);
    }

    @DeleteMapping("/{fileId}")
    public AckResponse delete(@PathVariable String fileId) {
        assetFileService.delete(TenantContext.currentTenant(), fileId);
        return AckResponse.of("deleted").withFileId(fileId);
    }

    @GetMapping("/{fileId}/download")
    public ResponseEntity<Resource> download(@PathVariable String fileId) {
        String tenantId = TenantContext.currentTenant();
        AssetFile file = assetFileService.findActiveOrThrow(tenantId, fileId);
        Resource resource = fileContentService.asDownload(tenantId, fileId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + safeHeader(file.displayName()) + "\"")
                .header("X-File-Id", file.fileId())
                .header("X-File-Name", file.displayName())
                .header("X-Content-Type",
                        StringUtils.hasText(file.contentType()) ? file.contentType() : "application/octet-stream")
                .body(resource);
    }

    private String safeHeader(String value) {
        if (!StringUtils.hasText(value)) {
            return "file";
        }
        return value.replace("\\", "_").replace("\"", "'").replace("\n", "_").replace("\r", "_");
    }
}
