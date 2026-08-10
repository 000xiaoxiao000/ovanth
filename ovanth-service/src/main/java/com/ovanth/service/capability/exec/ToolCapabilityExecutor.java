package com.ovanth.service.capability.exec;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ovanth.service.capability.domain.CapabilityKind;
import com.ovanth.service.capability.domain.ResolvedCapability;
import com.ovanth.service.model.AiTaskRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * TOOL 类型执行器（设计 §7.2 保守方案）。
 * 解析并校验 tool_policy 结构；将声明的工具清单以结构化文本注入 prompt；
 * 实际工具调用仍走现有 toolRequest 通路，不自动编排 → 显式标记降级
 * {@code TOOL_ORCHESTRATION_NOT_IMPLEMENTED}。后续实现真实编排时只替换本类。
 */
@Component
public class ToolCapabilityExecutor implements CapabilityExecutor {

    public static final String DEGRADE_REASON = "TOOL_ORCHESTRATION_NOT_IMPLEMENTED";

    private final ObjectMapper objectMapper;
    private final PromptCapabilityExecutor promptExecutor;

    public ToolCapabilityExecutor(ObjectMapper objectMapper, PromptCapabilityExecutor promptExecutor) {
        this.objectMapper = objectMapper;
        this.promptExecutor = promptExecutor;
    }

    @Override
    public CapabilityKind kind() {
        return CapabilityKind.TOOL;
    }

    @Override
    public ExecutionPlan plan(ResolvedCapability capability, AiTaskRequest request) {
        List<String> tools = parseToolNames(capability);
        String basePrompt = promptExecutor.plan(capability, request).systemPrompt();
        String systemPrompt = injectTools(basePrompt, tools);
        return ExecutionPlan.degraded(systemPrompt, tools, DEGRADE_REASON);
    }

    private List<String> parseToolNames(ResolvedCapability capability) {
        String toolPolicy = capability == null || capability.version() == null
                ? null : capability.version().toolPolicy();
        if (!StringUtils.hasText(toolPolicy)) {
            throw new IllegalArgumentException("TOOL capability has empty tool_policy");
        }
        try {
            JsonNode node = objectMapper.readTree(toolPolicy);
            JsonNode tools = node == null ? null : node.get("tools");
            if (tools == null || !tools.isArray()) {
                throw new IllegalArgumentException("tool_policy must contain a 'tools' array");
            }
            List<String> names = new ArrayList<>();
            for (JsonNode tool : tools) {
                String name = tool == null ? null
                        : (tool.isTextual() ? tool.asText()
                        : (tool.has("name") ? tool.get("name").asText(null) : null));
                if (StringUtils.hasText(name)) {
                    names.add(name.trim());
                }
            }
            if (names.isEmpty()) {
                throw new IllegalArgumentException("tool_policy 'tools' array is empty");
            }
            return names;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("invalid tool_policy JSON: " + e.getMessage(), e);
        }
    }

    private String injectTools(String basePrompt, List<String> tools) {
        StringBuilder builder = new StringBuilder();
        builder.append("可调用工具清单：\n");
        for (String tool : tools) {
            builder.append("- ").append(tool).append('\n');
        }
        if (StringUtils.hasText(basePrompt)) {
            builder.append('\n').append(basePrompt);
        }
        return builder.toString();
    }
}
