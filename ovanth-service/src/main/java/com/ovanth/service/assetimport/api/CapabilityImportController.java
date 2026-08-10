package com.ovanth.service.assetimport.api;

import com.ovanth.service.assetimport.dto.ImportPreviewResponse;
import com.ovanth.service.assetimport.dto.ImportRequest;
import com.ovanth.service.assetimport.dto.ImportResultResponse;
import com.ovanth.service.assetimport.service.FileToCapabilityImportService;
import com.ovanth.service.platform.tenant.TenantContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * 文件 → 能力导入 API（设计 §8.1 / §10.2，依赖 1）。
 */
@RestController
@RequestMapping("/api/console/files/{fileId}")
public class CapabilityImportController {

    private final FileToCapabilityImportService importService;

    public CapabilityImportController(FileToCapabilityImportService importService) {
        this.importService = importService;
    }

    @GetMapping("/capability-preview")
    public ImportPreviewResponse preview(@PathVariable String fileId) throws IOException {
        return importService.preview(TenantContext.currentTenant(), fileId);
    }

    @PostMapping("/capability-import")
    public ImportResultResponse importSelected(@PathVariable String fileId,
                                               @RequestBody ImportRequest request) throws IOException {
        return importService.importSelected(TenantContext.currentTenant(), fileId, request);
    }
}
