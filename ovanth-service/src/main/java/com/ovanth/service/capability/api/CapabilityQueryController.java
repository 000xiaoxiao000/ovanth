package com.ovanth.service.capability.api;

import com.ovanth.service.capability.domain.ResolvedCapability;
import com.ovanth.service.capability.dto.CapabilityDetail;
import com.ovanth.service.capability.dto.CapabilitySummary;
import com.ovanth.service.capability.dto.CapabilityVersionSummary;
import com.ovanth.service.capability.dto.ResolveResponse;
import com.ovanth.service.capability.service.CapabilityCatalogService;
import com.ovanth.service.capability.service.CapabilityResolveService;
import com.ovanth.service.model.AiTaskRequest;
import com.ovanth.service.platform.tenant.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 能力只读查询 API（设计 §8.1，重写自 AiSkillController，依赖 2）。
 * 兼容别名：{@code /api/ai/skills} 仍可访问（@Deprecated，响应头 Deprecation: true）。
 */
@RestController
@RequestMapping({"/api/ai/capabilities", "/api/ai/skills"})
public class CapabilityQueryController {

    private final CapabilityCatalogService catalogService;
    private final CapabilityResolveService resolveService;

    public CapabilityQueryController(CapabilityCatalogService catalogService,
                                     CapabilityResolveService resolveService) {
        this.catalogService = catalogService;
        this.resolveService = resolveService;
    }

    @GetMapping
    public List<CapabilitySummary> list(HttpServletRequest request, HttpServletResponse response) {
        markDeprecatedIfLegacy(request, response);
        return catalogService.list(TenantContext.currentTenant());
    }

    @GetMapping("/{skillKey}")
    public CapabilityDetail get(@PathVariable String skillKey,
                                HttpServletRequest request, HttpServletResponse response) {
        markDeprecatedIfLegacy(request, response);
        return catalogService.detail(TenantContext.currentTenant(), skillKey);
    }

    @GetMapping("/{skillKey}/versions")
    public List<CapabilityVersionSummary> versions(@PathVariable String skillKey,
                                                   HttpServletRequest request, HttpServletResponse response) {
        markDeprecatedIfLegacy(request, response);
        return catalogService.versions(TenantContext.currentTenant(), skillKey);
    }

    @GetMapping("/resolve")
    public ResolveResponse resolve(@RequestParam String applicationId,
                                   @RequestParam(required = false) String intent,
                                   @RequestParam(required = false) String skillKey,
                                   @RequestParam(required = false) String skillVersion,
                                   HttpServletRequest request, HttpServletResponse response) {
        markDeprecatedIfLegacy(request, response);
        AiTaskRequest req = new AiTaskRequest();
        req.setApplicationId(applicationId);
        req.setIntent(intent);
        req.setSkillKey(skillKey);
        req.setSkillVersion(skillVersion);
        ResolvedCapability resolved = resolveService.resolve(TenantContext.currentTenant(), req);
        if (resolved == null) {
            return ResolveResponse.unresolved(TenantContext.currentTenant());
        }
        return new ResolveResponse(
                true,
                TenantContext.currentTenant(),
                resolved.skillKey(),
                resolved.skillName(),
                resolved.kind(),
                resolved.skillVersion(),
                resolved.capability().description(),
                resolved.binding() == null ? null : resolved.binding().applicationId(),
                resolved.binding() == null ? null : resolved.binding().intent());
    }

    private void markDeprecatedIfLegacy(HttpServletRequest request, HttpServletResponse response) {
        String uri = request.getRequestURI();
        if (uri != null && uri.contains("/api/ai/skills")) {
            response.setHeader("Deprecation", "true");
        }
    }
}
