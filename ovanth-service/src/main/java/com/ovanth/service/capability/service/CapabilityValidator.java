package com.ovanth.service.capability.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ovanth.service.capability.domain.CapabilityKind;
import com.ovanth.service.capability.domain.CapabilityVersion;
import com.ovanth.service.capability.dto.CapabilityUpsertRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 按类型差异化校验（设计 §7.3，修复 P4）。在保存版本 / 主档时执行。
 *
 * <table>
 *   <tr><th>Kind</th><th>必填</th><th>禁止</th><th>额外</th></tr>
 *   <tr><td>PROMPT</td><td>instruction 非空白</td><td>tool_policy / flow_config 为空</td><td>instruction ≤ 32KB</td></tr>
 *   <tr><td>TOOL</td><td>tool_policy 非空</td><td>flow_config 为空</td><td>合法 JSON 且含 tools 数组</td></tr>
 *   <tr><td>FLOW</td><td>flow_config 非空</td><td>tool_policy 为空</td><td>合法 JSON</td></tr>
 * </table>
 */
@Component
public class CapabilityValidator {

    public static final int MAX_INSTRUCTION_BYTES = 32 * 1024;

    private final ObjectMapper objectMapper;

    public CapabilityValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void validateMeta(CapabilityUpsertRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("capability request is required");
        }
        if (!StringUtils.hasText(req.skillKey())) {
            throw new IllegalArgumentException("skillKey is required");
        }
        if (!StringUtils.hasText(req.skillName())) {
            throw new IllegalArgumentException("skillName is required");
        }
        if (req.skillType() == null) {
            throw new IllegalArgumentException("skillType is required");
        }
    }

    public void validateVersion(CapabilityKind kind, CapabilityVersion v) {
        if (kind == null) {
            throw new IllegalArgumentException("skillType is required");
        }
        if (v == null) {
            throw new IllegalArgumentException("version is required");
        }
        if (!StringUtils.hasText(v.version())) {
            throw new IllegalArgumentException("version name is required");
        }
        switch (kind) {
            case PROMPT -> {
                requireText(v.instruction(), "instruction is required for PROMPT capability");
                rejectText(v.toolPolicy(), "tool_policy must be empty for PROMPT capability");
                rejectText(v.flowConfig(), "flow_config must be empty for PROMPT capability");
                if (v.instruction().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_INSTRUCTION_BYTES) {
                    throw new IllegalArgumentException("instruction exceeds 32KB limit");
                }
            }
            case TOOL -> {
                requireText(v.toolPolicy(), "tool_policy is required for TOOL capability");
                rejectText(v.flowConfig(), "flow_config must be empty for TOOL capability");
                requireJsonWithTools(v.toolPolicy());
            }
            case FLOW -> {
                requireText(v.flowConfig(), "flow_config is required for FLOW capability");
                rejectText(v.toolPolicy(), "tool_policy must be empty for FLOW capability");
                requireJson(v.flowConfig());
            }
            default -> throw new IllegalArgumentException("unsupported skillType: " + kind);
        }
    }

    private void requireText(String value, String message) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalArgumentException(message);
        }
    }

    private void rejectText(String value, String message) {
        if (StringUtils.hasText(value)) {
            throw new IllegalArgumentException(message);
        }
    }

    private void requireJson(String value) {
        try {
            objectMapper.readTree(value);
        } catch (Exception e) {
            throw new IllegalArgumentException("must be valid JSON: " + e.getMessage(), e);
        }
    }

    private void requireJsonWithTools(String value) {
        try {
            JsonNode node = objectMapper.readTree(value);
            JsonNode tools = node == null ? null : node.get("tools");
            if (tools == null || !tools.isArray() || tools.isEmpty()) {
                throw new IllegalArgumentException("tool_policy must contain a non-empty 'tools' array");
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("tool_policy must be valid JSON: " + e.getMessage(), e);
        }
    }
}
