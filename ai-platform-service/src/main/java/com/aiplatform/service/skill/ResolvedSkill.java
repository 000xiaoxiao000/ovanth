package com.aiplatform.service.skill;

import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;

public record ResolvedSkill(SkillDefinition definition, SkillBinding binding) {

    public String skillKey() {
        return definition == null ? null : definition.skillKey();
    }

    public String skillVersion() {
        return definition == null ? null : definition.version();
    }

    public String buildSystemPrompt(String basePrompt) {
        if (definition == null || !StringUtils.hasText(definition.instruction())) {
            return basePrompt;
        }
        String prefix = definition.skillName();
        StringBuilder builder = new StringBuilder();
        builder.append("技能名称：").append(StringUtils.hasText(prefix) ? prefix : definition.skillKey()).append('\n');
        if (StringUtils.hasText(definition.description())) {
            builder.append("技能说明：").append(definition.description()).append('\n');
        }
        builder.append("执行要求：").append(definition.instruction()).append('\n');
        if (StringUtils.hasText(basePrompt)) {
            builder.append('\n').append(basePrompt);
        }
        return builder.toString();
    }

    public Map<String, Object> metadata() {
        Map<String, Object> body = new LinkedHashMap<>();
        if (definition != null) {
            body.put("skillKey", definition.skillKey());
            body.put("skillName", definition.skillName());
            body.put("skillType", definition.skillType());
            body.put("skillVersion", definition.version());
            body.put("description", definition.description());
            body.put("toolPolicy", definition.toolPolicy());
        }
        if (binding != null) {
            body.put("applicationId", binding.applicationId());
            body.put("intent", binding.intent());
            body.put("bindingDefault", binding.defaultBinding());
            body.put("bindConfig", binding.bindConfig());
        }
        return body;
    }
}
