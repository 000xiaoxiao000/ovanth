package com.ovanth.service.capability.exec;

import com.ovanth.service.capability.domain.CapabilityKind;
import com.ovanth.service.capability.domain.ResolvedCapability;
import com.ovanth.service.capability.domain.exception.CapabilityNotExecutableException;
import com.ovanth.service.config.CapabilityProperties;
import com.ovanth.service.model.AiTaskRequest;
import org.springframework.stereotype.Component;

/**
 * FLOW 类型执行器（设计 §7.2）。默认 REJECT 拒绝执行（抛 CapabilityNotExecutableException），
 * 可通过配置 {@code ovanth.capability.flow-strategy=DEGRADE_TO_PROMPT} 放宽为按 PROMPT 降级执行。
 */
@Component
public class FlowCapabilityExecutor implements CapabilityExecutor {

    public static final String DEGRADE_REASON = "FLOW_NOT_SUPPORTED";

    private final CapabilityProperties properties;
    private final PromptCapabilityExecutor promptExecutor;

    public FlowCapabilityExecutor(CapabilityProperties properties, PromptCapabilityExecutor promptExecutor) {
        this.properties = properties;
        this.promptExecutor = promptExecutor;
    }

    @Override
    public CapabilityKind kind() {
        return CapabilityKind.FLOW;
    }

    @Override
    public ExecutionPlan plan(ResolvedCapability capability, AiTaskRequest request) {
        if (!properties.isFlowDegradeAllowed()) {
            throw new CapabilityNotExecutableException(capability.skillKey(), "FLOW_NOT_SUPPORTED");
        }
        String systemPrompt = promptExecutor.plan(capability, request).systemPrompt();
        return ExecutionPlan.degraded(systemPrompt, java.util.List.of(), DEGRADE_REASON);
    }
}
