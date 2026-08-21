package com.ovanth.service.platform.api;

import com.ovanth.service.model.ModelProvider;
import com.ovanth.service.platform.tenant.TenantContext;
import com.ovanth.service.service.ModelProviderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 模型提供者控制台 API（设计 §8.1，拆自 AiConsoleController，依赖 1）。
 */
@RestController
@RequestMapping("/api/console/providers")
public class ProviderConsoleController {

    private final ModelProviderService providerService;

    public ProviderConsoleController(ModelProviderService providerService) {
        this.providerService = providerService;
    }

    @GetMapping
    public List<ModelProvider> list() {
        return providerService.list(TenantContext.currentTenant());
    }

    @GetMapping("/{name}/secret")
    public String getSecret(@PathVariable String name) {
        return providerService.getSecret(TenantContext.currentTenant(), name);
    }

    @PostMapping
    public ModelProviderService.ModelProviderView save(@RequestBody ModelProviderService.ProviderCommand command) {
        return providerService.saveAndReturn(TenantContext.currentTenant(), command);
    }
}
