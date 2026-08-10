package com.ovanth.service.capability.api;

import com.ovanth.service.capability.dto.CapabilityDetail;
import com.ovanth.service.capability.dto.CapabilitySummary;
import com.ovanth.service.capability.dto.CapabilityUpsertRequest;
import com.ovanth.service.capability.dto.CapabilityVersionSummary;
import com.ovanth.service.capability.dto.CapabilityVersionUpsertRequest;
import com.ovanth.service.capability.dto.PublishRequest;
import com.ovanth.service.capability.service.CapabilityCatalogService;
import com.ovanth.service.capability.service.CapabilityCommandService;
import com.ovanth.service.platform.dto.AckResponse;
import com.ovanth.service.platform.tenant.TenantContext;
import org.springframework.http.ResponseEntity;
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
 * 能力主档控制台 API（设计 §8.1，拆自 AiConsoleController，依赖 ≤ 2）。
 * 租户来自 {@link TenantContext}（X-Tenant-Id 头，修复 P8），不再有 @RequestParam tenantId。
 */
@RestController
@RequestMapping("/api/console/capabilities")
public class CapabilityConsoleController {

    private final CapabilityCatalogService catalogService;
    private final CapabilityCommandService commandService;

    public CapabilityConsoleController(CapabilityCatalogService catalogService,
                                       CapabilityCommandService commandService) {
        this.catalogService = catalogService;
        this.commandService = commandService;
    }

    @GetMapping
    public List<CapabilitySummary> list() {
        return catalogService.list(TenantContext.currentTenant());
    }

    @PostMapping
    public AckResponse createOrUpdate(@RequestBody CapabilityUpsertRequest req) {
        commandService.createOrUpdate(TenantContext.currentTenant(), req);
        return AckResponse.of("saved").withSkillKey(req == null ? null : req.skillKey());
    }

    @GetMapping("/{skillKey}")
    public CapabilityDetail detail(@PathVariable String skillKey) {
        return catalogService.detail(TenantContext.currentTenant(), skillKey);
    }

    @GetMapping("/{skillKey}/versions")
    public List<CapabilityVersionSummary> versions(@PathVariable String skillKey) {
        return catalogService.versions(TenantContext.currentTenant(), skillKey);
    }

    @PostMapping("/{skillKey}/versions")
    public AckResponse saveVersion(@PathVariable String skillKey,
                                     @RequestBody CapabilityVersionUpsertRequest req) {
        commandService.saveVersion(TenantContext.currentTenant(), skillKey, req);
        return AckResponse.of("saved").withSkillKey(skillKey)
                .withVersion(req == null ? null : req.version());
    }

    @PostMapping("/{skillKey}/publish")
    public AckResponse publish(@PathVariable String skillKey, @RequestBody PublishRequest req) {
        commandService.publish(TenantContext.currentTenant(), skillKey, req == null ? null : req.version());
        return AckResponse.of("published").withSkillKey(skillKey)
                .withVersion(req == null ? null : req.version());
    }

    @PostMapping("/{skillKey}/archive")
    public AckResponse archive(@PathVariable String skillKey, @RequestBody PublishRequest req) {
        commandService.archive(TenantContext.currentTenant(), skillKey, req == null ? null : req.version());
        return AckResponse.of("archived").withSkillKey(skillKey)
                .withVersion(req == null ? null : req.version());
    }

    @PutMapping("/{skillKey}/enabled")
    public AckResponse setEnabled(@PathVariable String skillKey, @RequestBody EnabledBody body) {
        commandService.setEnabled(TenantContext.currentTenant(), skillKey, body != null && body.enabled());
        return AckResponse.of("enabled").withEnabled(body != null && body.enabled()).withSkillKey(skillKey);
    }

    @DeleteMapping("/{skillKey}")
    public AckResponse delete(@PathVariable String skillKey) {
        commandService.delete(TenantContext.currentTenant(), skillKey);
        return AckResponse.of("deleted").withSkillKey(skillKey);
    }

    public record EnabledBody(boolean enabled) {
    }
}
