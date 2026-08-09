package com.aiplatform.service.file;

import com.aiplatform.service.model.AiFile;
import com.aiplatform.service.skill.SkillCatalogService;
import com.aiplatform.service.skill.SkillRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AiFileSkillImportService {

    private final AiFileService fileService;
    private final SkillCatalogService skillCatalogService;
    private final ObjectMapper objectMapper;

    public AiFileSkillImportService(AiFileService fileService,
                                    SkillCatalogService skillCatalogService,
                                    ObjectMapper objectMapper) {
        this.fileService = fileService;
        this.skillCatalogService = skillCatalogService;
        this.objectMapper = objectMapper;
    }

    public PreviewResult preview(String tenantId, String fileId) throws IOException {
        AiFile file = fileService.get(tenantId, fileId)
                .orElseThrow(() -> new IllegalArgumentException("file not found: " + fileId));
        String text = Files.readString(fileService.resolvePath(file), StandardCharsets.UTF_8);
        List<PreviewItem> items = parse(text, file);
        return new PreviewResult(file.fileId(), file.displayName(), items);
    }

    public ImportResult importSelected(String tenantId, String fileId, List<ImportCommand> commands) {
        AiFile file = fileService.get(tenantId, fileId)
                .orElseThrow(() -> new IllegalArgumentException("file not found: " + fileId));
        if (commands == null || commands.isEmpty()) {
            throw new IllegalArgumentException("import items are required");
        }
        List<Map<String, Object>> results = new ArrayList<>();
        for (ImportCommand command : commands) {
            if (command == null || !command.selected()) {
                continue;
            }
            String skillKey = normalizeSkillKey(command.skillKey(), command.skillName(), file.displayName());
            String skillName = StringUtils.hasText(command.skillName()) ? command.skillName().trim() : skillKey;
            String skillType = normalizeSkillType(command.skillType());
            String version = StringUtils.hasText(command.version()) ? command.version().trim() : "v1";
            skillCatalogService.saveSkill(tenantId, new SkillRepository.SkillUpsertCommand(
                    skillKey,
                    skillName,
                    skillType,
                    trimToNull(command.description()),
                    trimToNull(command.instruction()),
                    trimToNull(command.toolPolicy()),
                    command.enabled(),
                    command.defaultSkill(),
                    version,
                    null));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("skillKey", skillKey);
            row.put("skillName", skillName);
            row.put("version", version);
            row.put("status", "saved");
            results.add(row);
        }
        return new ImportResult(file.fileId(), results.size(), results);
    }

    private List<PreviewItem> parse(String text, AiFile file) {
        try {
            JsonNode root = objectMapper.readTree(text);
            if (root == null) {
                return List.of(suggestFromText(text, file));
            }
            if (root.isArray()) {
                List<PreviewItem> items = new ArrayList<>();
                for (JsonNode node : root) {
                    items.add(fromNode(node, file, items.size() + 1));
                }
                return items;
            }
            if (root.isObject() && root.has("skills") && root.get("skills").isArray()) {
                List<PreviewItem> items = new ArrayList<>();
                for (JsonNode node : root.get("skills")) {
                    items.add(fromNode(node, file, items.size() + 1));
                }
                return items;
            }
            if (root.isObject() && root.has("items") && root.get("items").isArray()) {
                List<PreviewItem> items = new ArrayList<>();
                for (JsonNode node : root.get("items")) {
                    items.add(fromNode(node, file, items.size() + 1));
                }
                return items;
            }
            return List.of(fromNode(root, file, 1));
        } catch (Exception ignore) {
            return List.of(suggestFromText(text, file));
        }
    }

    private PreviewItem fromNode(JsonNode node, AiFile file, int index) {
        String skillKey = readText(node, "skillKey");
        String skillName = readText(node, "skillName");
        String skillType = readText(node, "skillType");
        String version = readText(node, "version");
        String description = readText(node, "description");
        String instruction = readText(node, "instruction");
        String toolPolicy = readText(node, "toolPolicy");
        boolean enabled = readBoolean(node, "enabled", true);
        boolean defaultSkill = readBoolean(node, "defaultSkill", index == 1);
        String reason = validateCandidate(skillKey, skillName, instruction);
        boolean valid = reason == null;
        return new PreviewItem(index,
                normalizeSkillKey(skillKey, skillName, file.displayName()),
                StringUtils.hasText(skillName) ? skillName.trim() : displayNameFromFile(file.displayName()),
                normalizeSkillType(skillType),
                trimToNull(description),
                trimToNull(instruction),
                trimToNull(toolPolicy),
                StringUtils.hasText(version) ? version.trim() : "v1",
                enabled,
                defaultSkill,
                valid,
                reason,
                valid);
    }

    private PreviewItem suggestFromText(String text, AiFile file) {
        String instruction = trimToNull(text);
        String skillName = displayNameFromFile(file.displayName());
        String skillKey = normalizeSkillKey(null, skillName, file.displayName());
        String reason = StringUtils.hasText(instruction) ? null : "文件内容为空";
        boolean valid = reason == null;
        return new PreviewItem(1, skillKey, skillName, "PROMPT", skillName, instruction, null,
                "v1", true, true, valid, reason, valid);
    }

    private String validateCandidate(String skillKey, String skillName, String instruction) {
        if (!StringUtils.hasText(skillKey) && !StringUtils.hasText(skillName)) {
            return "缺少 skillKey 或 skillName";
        }
        if (!StringUtils.hasText(instruction)) {
            return "缺少 instruction";
        }
        return null;
    }

    private String normalizeSkillKey(String skillKey, String skillName, String fileName) {
        if (StringUtils.hasText(skillKey)) {
            return skillKey.trim();
        }
        String base = StringUtils.hasText(skillName) ? skillName : fileName;
        if (!StringUtils.hasText(base)) {
            return "skill";
        }
        String normalized = base.trim().toLowerCase()
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^_|_$", "");
        return StringUtils.hasText(normalized) ? normalized : "skill";
    }

    private String normalizeSkillType(String skillType) {
        if (!StringUtils.hasText(skillType)) {
            return "PROMPT";
        }
        String trimmed = skillType.trim().toUpperCase();
        return switch (trimmed) {
            case "PROMPT", "TOOL", "FLOW" -> trimmed;
            default -> "PROMPT";
        };
    }

    private String displayNameFromFile(String fileName) {
        if (!StringUtils.hasText(fileName)) {
            return "新能力";
        }
        String cleaned = fileName.trim();
        int dot = cleaned.lastIndexOf('.');
        if (dot > 0) {
            cleaned = cleaned.substring(0, dot);
        }
        return cleaned.isBlank() ? "新能力" : cleaned;
    }

    private String readText(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private boolean readBoolean(JsonNode node, String field, boolean fallback) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? fallback : value.asBoolean(fallback);
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    public record PreviewResult(String fileId, String fileName, List<PreviewItem> items) {
    }

    public record PreviewItem(int index, String skillKey, String skillName, String skillType, String description,
                              String instruction, String toolPolicy, String version, boolean enabled,
                              boolean defaultSkill, boolean valid, String reason, boolean suggestedSelected) {
    }

    public record ImportCommand(boolean selected, String skillKey, String skillName, String skillType,
                                String description, String instruction, String toolPolicy, String version,
                                boolean enabled, boolean defaultSkill) {
    }

    public record ImportResult(String fileId, int importedCount, List<Map<String, Object>> items) {
    }
}
