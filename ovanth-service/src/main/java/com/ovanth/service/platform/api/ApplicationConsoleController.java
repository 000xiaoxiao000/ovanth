package com.ovanth.service.platform.api;

import com.ovanth.service.model.ApplicationRegistry;
import com.ovanth.service.model.ModelProvider;
import com.ovanth.service.platform.dto.AckResponse;
import com.ovanth.service.platform.tenant.TenantContext;
import com.ovanth.service.repository.ApplicationRegistryRepository;
import com.ovanth.service.repository.ApplicationUsageRepository;
import com.ovanth.service.service.ModelProviderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 业务线接入控制台 API（设计 §业务线接入模块）。
 * 回答：哪些业务线接入了平台、接入了什么模型（租户可用模型列表近似）、使用情况如何。
 */
@RestController
@RequestMapping("/api/console/applications")
public class ApplicationConsoleController {

    private final ApplicationRegistryRepository registry;
    private final ApplicationUsageRepository usage;
    private final ModelProviderService providers;

    public ApplicationConsoleController(ApplicationRegistryRepository registry,
                                       ApplicationUsageRepository usage,
                                       ModelProviderService providers) {
        this.registry = registry;
        this.usage = usage;
        this.providers = providers;
    }

    @GetMapping
    public List<ApplicationSummary> list() {
        String tenant = TenantContext.currentTenant();
        Map<String, ApplicationUsageRepository.UsageRow> usageMap = usage.usageByTenant(tenant).stream()
                .collect(Collectors.toMap(ApplicationUsageRepository.UsageRow::applicationId,
                        Function.identity()));
        return registry.list(tenant).stream().map(r -> {
            ApplicationUsageRepository.UsageRow u = usageMap.get(r.getApplicationId());
            return new ApplicationSummary(r.getId(), r.getApplicationId(), r.getName(), r.getOwner(),
                    r.getStatus(), u == null ? 0 : u.total(), u == null ? 0 : u.success(),
                    u == null ? 0 : u.failed(), u == null ? null : u.lastActive());
        }).toList();
    }

    /**
     * 发现尚未注册的业务线：从 ai_draft 已出现的 application_id 中排除 registry 已有记录。
     * 用于新增业务线时自动带出可选标识，避免手工录入。
     */
    @GetMapping("/discover")
    public List<DiscoverCandidate> discover() {
        String tenant = TenantContext.currentTenant();
        List<String> registered = registry.list(tenant).stream()
                .map(ApplicationRegistry::getApplicationId)
                .toList();
        return usage.discoverUnregistered(tenant, registered).stream()
                .map(u -> new DiscoverCandidate(u.applicationId(), u.total(), u.lastActive()))
                .toList();
    }

    @PostMapping
    public AckResponse save(@RequestBody ApplicationUpsertRequest req) {
        String tenant = TenantContext.currentTenant();
        registry.upsert(tenant, req.applicationId(), req.name(), req.description(),
                req.owner(), req.status() == null ? "ACTIVE" : req.status());
        return AckResponse.of("saved").withTenantId(tenant);
    }

    @GetMapping("/{applicationId}")
    public ApplicationDetail detail(@PathVariable String applicationId) {
        String tenant = TenantContext.currentTenant();
        ApplicationRegistry r = registry.find(tenant, applicationId).orElseThrow(
                () -> new IllegalArgumentException("application not found: " + applicationId));
        ApplicationUsageRepository.UsageRow u = usage.usageByTenant(tenant).stream()
                .filter(x -> x.applicationId().equals(applicationId))
                .findFirst().orElse(null);
        List<ModelProvider> models = providers.list(tenant);
        return new ApplicationDetail(r.getApplicationId(), r.getName(), r.getDescription(),
                r.getOwner(), r.getStatus(), u == null ? 0 : u.total(), u == null ? 0 : u.success(),
                u == null ? 0 : u.failed(), u == null ? null : u.lastActive(), models);
    }

    @PostMapping("/{applicationId}/deactivate")
    public AckResponse deactivate(@PathVariable String applicationId) {
        String tenant = TenantContext.currentTenant();
        registry.deactivate(tenant, applicationId);
        return AckResponse.of("deactivated").withTenantId(tenant);
    }

    public record ApplicationSummary(Long id, String applicationId, String name, String owner,
                                     String status, long total, long success, long failed,
                                     OffsetDateTime lastActive) {
    }

    public record ApplicationDetail(String applicationId, String name, String description, String owner,
                                    String status, long total, long success, long failed,
                                    OffsetDateTime lastActive, List<ModelProvider> availableModels) {
    }

    public record ApplicationUpsertRequest(String applicationId, String name, String description,
                                           String owner, String status) {
    }

    public record DiscoverCandidate(String applicationId, long total, OffsetDateTime lastActive) {
    }
}
