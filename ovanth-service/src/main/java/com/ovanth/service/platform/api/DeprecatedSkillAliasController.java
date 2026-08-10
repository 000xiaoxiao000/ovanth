package com.ovanth.service.platform.api;

import com.ovanth.service.capability.domain.CapabilityKind;
import com.ovanth.service.capability.domain.VersionSource;
import com.ovanth.service.capability.dto.CapabilitySummary;
import com.ovanth.service.capability.dto.CapabilityUpsertRequest;
import com.ovanth.service.capability.dto.CapabilityVersionSummary;
import com.ovanth.service.capability.dto.CapabilityVersionUpsertRequest;
import com.ovanth.service.capability.dto.PublishRequest;
import com.ovanth.service.capability.service.CapabilityCatalogService;
import com.ovanth.service.capability.service.CapabilityCommandService;
import com.ovanth.service.platform.dto.AckResponse;
import com.ovanth.service.platform.tenant.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 旧版 {@code /api/console/skills*} 兼容别名（设计 §8.1，@Deprecated，一个发布周期后删除）。
 * 语义映射（相对旧实现的有意变化）：
 * <ul>
 *   <li>POST 旧 body（含 version/instruction/defaultSkill）→ createOrUpdate + saveVersion(publish=defaultSkill)</li>
 *   <li>PUT versions/{version}/enabled（旧为版本级）→ 能力级 setEnabled（P11：enabled 改为能力级开关）</li>
 *   <li>DELETE versions/{version}（旧为删除版本）→ archive（新模型版本不可物理删除，归档等价）</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/console/skills")
@Deprecated
public class DeprecatedSkillAliasController {

    private final CapabilityCatalogService catalogService;
    private final CapabilityCommandService commandService;

    public DeprecatedSkillAliasController(CapabilityCatalogService catalogService,
                                          CapabilityCommandService commandService) {
        this.catalogService = catalogService;
        this.commandService = commandService;
    }

    @GetMapping
    public List<CapabilitySummary> list(HttpServletResponse response) {
        markDeprecated(response);
        return catalogService.list(TenantContext.currentTenant());
    }

    @PostMapping
    public AckResponse saveSkill(@RequestBody OldSkillBody body, HttpServletResponse response) {
        markDeprecated(response);
        if (body == null || !StringUtils.hasText(body.skillKey())) {
            throw new IllegalArgumentException("skillKey is required");
        }
        String tenantId = TenantContext.currentTenant();
        commandService.createOrUpdate(tenantId, new CapabilityUpsertRequest(
                body.skillKey(), body.skillName(), normalizeKind(body.skillType()), body.description(), body.enabled()));
        if (StringUtils.hasText(body.version())) {
            commandService.saveVersion(tenantId, body.skillKey(), new CapabilityVersionUpsertRequest(
                    body.version(), body.instruction(), body.toolPolicy(), null, null,
                    VersionSource.MANUAL, null, null, body.defaultSkill()));
        }
        return AckResponse.of("saved").withSkillKey(body.skillKey());
    }

    @GetMapping("/{skillKey}/versions")
    public List<CapabilityVersionSummary> versions(@PathVariable String skillKey, HttpServletResponse response) {
        markDeprecated(response);
        return catalogService.versions(TenantContext.currentTenant(), skillKey);
    }

    @PostMapping("/{skillKey}/publish")
    public AckResponse publish(@PathVariable String skillKey, @RequestBody PublishRequest req,
                                 HttpServletResponse response) {
        markDeprecated(response);
        commandService.publish(TenantContext.currentTenant(), skillKey, req == null ? null : req.version());
        return AckResponse.of("published").withSkillKey(skillKey)
                .withVersion(req == null ? null : req.version());
    }

    @PutMapping("/{skillKey}/versions/{version}/enabled")
    public AckResponse setEnabled(@PathVariable String skillKey,
                                    @PathVariable String version,
                                    @RequestBody EnabledBody body,
                                    HttpServletResponse response) {
        markDeprecated(response);
        commandService.setEnabled(TenantContext.currentTenant(), skillKey, body != null && body.enabled());
        return AckResponse.of("enabled").withEnabled(body != null && body.enabled())
                .withSkillKey(skillKey).withVersion(version);
    }

    @DeleteMapping("/{skillKey}/versions/{version}")
    public AckResponse deleteVersion(@PathVariable String skillKey,
                                       @PathVariable String version,
                                       HttpServletResponse response) {
        markDeprecated(response);
        commandService.archive(TenantContext.currentTenant(), skillKey, version);
        return AckResponse.of("deleted").withSkillKey(skillKey).withVersion(version);
    }

    private void markDeprecated(HttpServletResponse response) {
        response.setHeader("Deprecation", "true");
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

    public record OldSkillBody(String skillKey, String skillName, String skillType, String description,
                               String instruction, String toolPolicy, boolean enabled, boolean defaultSkill,
                               String version) {
    }

    public record EnabledBody(boolean enabled) {
    }
}
