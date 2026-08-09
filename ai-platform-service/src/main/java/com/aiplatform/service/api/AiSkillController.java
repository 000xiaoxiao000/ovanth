package com.aiplatform.service.api;

import com.aiplatform.service.model.AiTaskRequest;
import com.aiplatform.service.security.RequestScopeFilter;
import com.aiplatform.service.skill.ResolvedSkill;
import com.aiplatform.service.skill.SkillCatalogService;
import com.aiplatform.service.skill.SkillDefinition;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ai/skills")
public class AiSkillController {

    private final SkillCatalogService skillCatalogService;

    public AiSkillController(SkillCatalogService skillCatalogService) {
        this.skillCatalogService = skillCatalogService;
    }

    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> list(@RequestParam(required = false) String tenantId) {
        String scopeTenant = StringUtils.hasText(tenantId) ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        return ResponseEntity.ok(skillCatalogService.listSkills(scopeTenant).stream().map(this::summary).toList());
    }

    @GetMapping("/{skillKey}")
    public ResponseEntity<Map<String, Object>> get(@PathVariable String skillKey,
                                                   @RequestParam(required = false) String tenantId,
                                                   @RequestParam(required = false) String version) {
        String scopeTenant = StringUtils.hasText(tenantId) ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        if (StringUtils.hasText(version)) {
            return skillCatalogService.findSkill(scopeTenant, skillKey, version.trim())
                    .map(skill -> ResponseEntity.ok(detail(skill)))
                    .orElseGet(() -> ResponseEntity.notFound().build());
        }
        return skillCatalogService.findSkill(scopeTenant, skillKey)
                .map(skill -> ResponseEntity.ok(detail(skill)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/{skillKey}/versions")
    public ResponseEntity<List<Map<String, Object>>> versions(@PathVariable String skillKey,
                                                             @RequestParam(required = false) String tenantId) {
        String scopeTenant = StringUtils.hasText(tenantId) ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        return ResponseEntity.ok(skillCatalogService.listSkillVersions(scopeTenant, skillKey).stream()
                .map(this::summary).toList());
    }

    @GetMapping("/resolve")
    public ResponseEntity<Map<String, Object>> resolve(@RequestParam String applicationId,
                                                       @RequestParam(required = false) String intent,
                                                       @RequestParam(required = false) String skillKey,
                                                       @RequestParam(required = false) String skillVersion,
                                                       @RequestParam(required = false) String tenantId) {
        String scopeTenant = StringUtils.hasText(tenantId) ? tenantId.trim() : RequestScopeFilter.current().tenantId();
        AiTaskRequest request = new AiTaskRequest();
        request.setApplicationId(applicationId);
        request.setIntent(intent);
        request.setSkillKey(skillKey);
        request.setSkillVersion(skillVersion);
        ResolvedSkill resolvedSkill = skillCatalogService.resolve(scopeTenant, request);
        if (resolvedSkill == null) {
            return ResponseEntity.ok(Map.of("resolved", false));
        }
        Map<String, Object> body = new LinkedHashMap<>(resolvedSkill.metadata());
        body.put("tenantId", scopeTenant);
        body.put("resolved", true);
        return ResponseEntity.ok(body);
    }

    private Map<String, Object> summary(SkillDefinition skill) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("skillKey", skill.skillKey());
        body.put("skillName", skill.skillName());
        body.put("skillType", skill.skillType());
        body.put("description", skill.description());
        body.put("enabled", skill.enabled());
        body.put("defaultSkill", skill.defaultSkill());
        body.put("current", skill.defaultSkill());
        body.put("version", skill.version());
        body.put("publishedAt", skill.publishedAt() == null ? "" : skill.publishedAt().toString());
        return body;
    }

    private Map<String, Object> detail(SkillDefinition skill) {
        Map<String, Object> body = summary(skill);
        body.put("instruction", skill.instruction());
        body.put("toolPolicy", skill.toolPolicy());
        body.put("publishedAt", skill.publishedAt() == null ? "" : skill.publishedAt().toString());
        body.put("createdAt", skill.createdAt() == null ? "" : skill.createdAt().toString());
        body.put("updatedAt", skill.updatedAt() == null ? "" : skill.updatedAt().toString());
        return body;
    }
}
