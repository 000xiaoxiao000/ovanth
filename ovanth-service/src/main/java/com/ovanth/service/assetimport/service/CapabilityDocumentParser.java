package com.ovanth.service.assetimport.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ovanth.service.assetimport.dto.ImportPreviewItem;
import com.ovanth.service.capability.domain.CapabilityKind;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 能力文档解析器（设计 §10.1）。支持 JSON 数组 / {@code {skills:[]}} / {@code {items:[]}} /
 * 单个对象 / 纯文本兜底。按类型差异化校验（§7.3）：PROMPT 需 instruction，TOOL 需 tool_policy，
 * FLOW 需 flow_config；缺失即 valid=false（修复 P4）。
 */
@Component
public class CapabilityDocumentParser {

    private final ObjectMapper objectMapper;

    public CapabilityDocumentParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public List<ImportPreviewItem> parse(String text, String fallbackName) {
        if (!StringUtils.hasText(text)) {
            return List.of(suggestFromText(text, fallbackName));
        }
        try {
            JsonNode root = objectMapper.readTree(text);
            if (root == null) {
                return List.of(suggestFromText(text, fallbackName));
            }
            if (root.isArray()) {
                List<ImportPreviewItem> items = new ArrayList<>();
                for (JsonNode node : root) {
                    items.add(fromNode(node, fallbackName, items.size() + 1));
                }
                return items;
            }
            if (root.isObject() && root.has("skills") && root.get("skills").isArray()) {
                List<ImportPreviewItem> items = new ArrayList<>();
                for (JsonNode node : root.get("skills")) {
                    items.add(fromNode(node, fallbackName, items.size() + 1));
                }
                return items;
            }
            if (root.isObject() && root.has("items") && root.get("items").isArray()) {
                List<ImportPreviewItem> items = new ArrayList<>();
                for (JsonNode node : root.get("items")) {
                    items.add(fromNode(node, fallbackName, items.size() + 1));
                }
                return items;
            }
            return List.of(fromNode(root, fallbackName, 1));
        } catch (Exception ignore) {
            return List.of(suggestFromText(text, fallbackName));
        }
    }

    private ImportPreviewItem fromNode(JsonNode node, String fallbackName, int index) {
        String skillKey = readText(node, "skillKey");
        String skillName = readText(node, "skillName");
        CapabilityKind kind = normalizeKind(readText(node, "skillType"));
        String version = readText(node, "version");
        String description = readText(node, "description");
        String instruction = readText(node, "instruction");
        String toolPolicy = readText(node, "toolPolicy");
        String flowConfig = readText(node, "flowConfig");
        boolean enabled = readBoolean(node, "enabled", true);
        String reason = validateCandidate(skillKey, skillName, kind, instruction, toolPolicy, flowConfig);
        boolean valid = reason == null;
        String normalizedKey = normalizeSkillKey(skillKey, skillName, fallbackName);
        String normalizedName = StringUtils.hasText(skillName)
                ? skillName.trim()
                : displayNameFromFile(fallbackName);
        return new ImportPreviewItem(
                index,
                normalizedKey,
                normalizedName,
                kind,
                trimToNull(description),
                trimToNull(instruction),
                trimToNull(toolPolicy),
                trimToNull(flowConfig),
                StringUtils.hasText(version) ? version.trim() : "v1",
                enabled,
                valid,
                reason,
                valid);
    }

    private ImportPreviewItem suggestFromText(String text, String fallbackName) {
        String instruction = trimToNull(text);
        String skillName = displayNameFromFile(fallbackName);
        String skillKey = normalizeSkillKey(null, skillName, fallbackName);
        String reason = StringUtils.hasText(instruction) ? null : "文件内容为空";
        boolean valid = reason == null;
        return new ImportPreviewItem(1, skillKey, skillName, CapabilityKind.PROMPT, skillName, instruction,
                null, null, "v1", true, valid, reason, valid);
    }

    private String validateCandidate(String skillKey, String skillName, CapabilityKind kind,
                                     String instruction, String toolPolicy, String flowConfig) {
        if (!StringUtils.hasText(skillKey) && !StringUtils.hasText(skillName)) {
            return "缺少 skillKey 或 skillName";
        }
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

    private CapabilityKind normalizeKind(String skillType) {
        if (!StringUtils.hasText(skillType)) {
            return CapabilityKind.PROMPT;
        }
        return switch (skillType.trim().toUpperCase()) {
            case "TOOL" -> CapabilityKind.TOOL;
            case "FLOW" -> CapabilityKind.FLOW;
            default -> CapabilityKind.PROMPT;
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
}
