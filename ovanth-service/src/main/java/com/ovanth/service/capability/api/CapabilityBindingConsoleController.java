package com.ovanth.service.capability.api;

import com.ovanth.service.capability.dto.BindingSummary;
import com.ovanth.service.capability.dto.BindingUpsertRequest;
import com.ovanth.service.capability.service.CapabilityBindingService;
import com.ovanth.service.platform.dto.AckResponse;
import com.ovanth.service.platform.tenant.TenantContext;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 能力绑定控制台 API（设计 §8.1，依赖 1）。
 */
@RestController
@RequestMapping("/api/console/capability-bindings")
public class CapabilityBindingConsoleController {

    private final CapabilityBindingService bindingService;

    public CapabilityBindingConsoleController(CapabilityBindingService bindingService) {
        this.bindingService = bindingService;
    }

    @GetMapping
    public List<BindingSummary> list(@RequestParam String applicationId) {
        return bindingService.list(TenantContext.currentTenant(), applicationId);
    }

    @PostMapping
    public AckResponse save(@RequestBody BindingUpsertRequest req) {
        bindingService.save(TenantContext.currentTenant(), req);
        return AckResponse.of("saved").withApplicationId(req == null ? null : req.applicationId());
    }

    @DeleteMapping("/{id}")
    public AckResponse delete(@PathVariable long id) {
        bindingService.delete(TenantContext.currentTenant(), id);
        return AckResponse.of("deleted").withId(id);
    }
}
