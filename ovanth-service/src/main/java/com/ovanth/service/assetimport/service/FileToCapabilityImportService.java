package com.ovanth.service.assetimport.service;

import com.ovanth.service.assetimport.dto.ImportItem;
import com.ovanth.service.assetimport.dto.ImportPreviewItem;
import com.ovanth.service.assetimport.dto.ImportPreviewResponse;
import com.ovanth.service.assetimport.dto.ImportRequest;
import com.ovanth.service.assetimport.dto.ImportResultResponse;
import com.ovanth.service.capability.domain.CapabilityKind;
import com.ovanth.service.capability.domain.VersionSource;
import com.ovanth.service.capability.dto.CapabilityUpsertRequest;
import com.ovanth.service.capability.dto.CapabilityVersionUpsertRequest;
import com.ovanth.service.capability.service.CapabilityCommandService;
import com.ovanth.service.file.service.FileContentService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 文件 → 能力导入编排（设计 §3.1 / §9.3 / §10.1）。唯一允许同时依赖 capability 与 file 的层。
 *
 * <ul>
 *   <li>{@code importSelected} 整体 {@code @Transactional}：N 个能力要么全部成功要么全部回滚（修复 P5 导入侧）</li>
 *   <li>每个条目写入 {@code source_type='FILE_IMPORT'} / {@code source_file_id} / {@code source_digest}（修复 P4 溯源）</li>
 *   <li>拒绝 {@code valid=false} 条目，返回 status=rejected 与原因（修复 P4）</li>
 * </ul>
 */
@Service
public class FileToCapabilityImportService {

    private final FileContentService fileContentService;
    private final CapabilityCommandService capabilityCommandService;
    private final CapabilityDocumentParser parser;

    public FileToCapabilityImportService(FileContentService fileContentService,
                                         CapabilityCommandService capabilityCommandService,
                                         CapabilityDocumentParser parser) {
        this.fileContentService = fileContentService;
        this.capabilityCommandService = capabilityCommandService;
        this.parser = parser;
    }

    public ImportPreviewResponse preview(String tenantId, String fileId) throws IOException {
        String text = fileContentService.readText(tenantId, fileId);
        String displayName = fileContentService.displayName(tenantId, fileId);
        List<ImportPreviewItem> items = parser.parse(text, displayName);
        return new ImportPreviewResponse(fileId, displayName, items);
    }

    /**
     * 整体事务导入（设计 §9.3）。先 createOrUpdate 保证主档存在（携带 skillName/kind/description），
     * 再 saveVersion 写入版本 + 溯源；任一失败整体回滚。
     */
    @Transactional
    public ImportResultResponse importSelected(String tenantId, String fileId, ImportRequest request) throws IOException {
        String text = fileContentService.readText(tenantId, fileId);
        String digest = fileContentService.digest(tenantId, fileId);
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw new IllegalArgumentException("import items are required");
        }
        List<ImportResultResponse.ImportResultItem> results = new ArrayList<>();
        int imported = 0;
        for (ImportItem item : request.items()) {
            if (item == null || !item.selected()) {
                continue;
            }
            String skillKey = normalizeSkillKey(item.skillKey(), item.skillName(), fileId);
            String skillName = StringUtils.hasText(item.skillName()) ? item.skillName().trim() : skillKey;
            CapabilityKind kind = item.skillType() == null ? CapabilityKind.PROMPT : item.skillType();
            String version = StringUtils.hasText(item.version()) ? item.version().trim() : "v1";

            // 复算 valid（与预览一致），拒绝无效条目（修复 P4）
            String reason = validateItem(kind, item.instruction(), item.toolPolicy(), item.flowConfig());
            if (reason != null) {
                results.add(new ImportResultResponse.ImportResultItem(
                        skillKey, skillName, version, "rejected", reason));
                continue;
            }

            capabilityCommandService.createOrUpdate(tenantId, new CapabilityUpsertRequest(
                    skillKey, skillName, kind, trimToNull(item.description()), item.enabled()));
            capabilityCommandService.saveVersion(tenantId, skillKey, new CapabilityVersionUpsertRequest(
                    version,
                    trimToNull(item.instruction()),
                    trimToNull(item.toolPolicy()),
                    trimToNull(item.flowConfig()),
                    "imported from file " + fileId,
                    VersionSource.FILE_IMPORT,
                    fileId,
                    digest,
                    true));
            imported++;
            results.add(new ImportResultResponse.ImportResultItem(skillKey, skillName, version, "saved", null));
        }
        return new ImportResultResponse(fileId, imported, results);
    }

    private String validateItem(CapabilityKind kind, String instruction, String toolPolicy, String flowConfig) {
        if (kind == CapabilityKind.TOOL && !StringUtils.hasText(toolPolicy)) {
            return "TOOL 类型缺少 tool_policy";
        }
        if (kind == CapabilityKind.FLOW && !StringUtils.hasText(flowConfig)) {
            return "FLOW 类型缺少 flow_config";
        }
        if (!StringUtils.hasText(instruction)) {
            return "缺少 instruction";
        }
        return null;
    }

    private String normalizeSkillKey(String skillKey, String skillName, String fileId) {
        if (StringUtils.hasText(skillKey)) {
            return skillKey.trim();
        }
        String base = StringUtils.hasText(skillName) ? skillName : fileId;
        if (!StringUtils.hasText(base)) {
            return "skill";
        }
        String normalized = base.trim().toLowerCase()
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^_|_$", "");
        return StringUtils.hasText(normalized) ? normalized : "skill";
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
