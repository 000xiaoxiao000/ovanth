package com.ovanth.service.capability.exec;

import com.ovanth.service.capability.domain.Capability;
import com.ovanth.service.capability.domain.CapabilityKind;
import com.ovanth.service.capability.domain.CapabilityVersion;
import com.ovanth.service.capability.domain.ResolvedCapability;
import com.ovanth.service.model.AiTaskRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * PROMPT 类型执行器（设计 §7.2）。与重构前 {@code ResolvedSkill.buildSystemPrompt}
 * 逐字符一致（验收标准硬约束），仅将内容来源从 SkillDefinition 换为 CapabilityVersion。
 */
@Component
public class PromptCapabilityExecutor implements CapabilityExecutor {

    @Override
    public CapabilityKind kind() {
        return CapabilityKind.PROMPT;
    }

    @Override
    public ExecutionPlan plan(ResolvedCapability capability, AiTaskRequest request) {
        String basePrompt = readBasePrompt(request);
        return ExecutionPlan.normal(buildSystemPrompt(capability, basePrompt));
    }

    /**
     * 复刻旧 {@code buildSystemPrompt} 的逐字行为：
     * <pre>
     * 技能名称：{name || key}
     * [技能说明：{description}]
     * 执行要求：{instruction}
     * [\n{basePrompt}]
     * </pre>
     */
    String buildSystemPrompt(ResolvedCapability capability, String basePrompt) {
        Capability c = capability.capability();
        CapabilityVersion v = capability.version();
        if (c == null || v == null || !StringUtils.hasText(v.instruction())) {
            return basePrompt;
        }
        StringBuilder builder = new StringBuilder();
        builder.append("技能名称：").append(StringUtils.hasText(c.skillName()) ? c.skillName() : c.skillKey()).append('\n');
        if (StringUtils.hasText(c.description())) {
            builder.append("技能说明：").append(c.description()).append('\n');
        }
        builder.append("执行要求：").append(v.instruction()).append('\n');
        if (StringUtils.hasText(basePrompt)) {
            builder.append('\n').append(basePrompt);
        }
        return builder.toString();
    }

    private String readBasePrompt(AiTaskRequest request) {
        Object system = request == null || request.getContext() == null ? null : request.getContext().get("system");
        if (system == null || !StringUtils.hasText(String.valueOf(system))) {
            return "You are a helpful AI assistant.";
        }
        return String.valueOf(system);
    }
}
