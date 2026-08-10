package com.ovanth.service.capability.exec;

import com.ovanth.service.capability.domain.CapabilityKind;
import com.ovanth.service.capability.domain.ResolvedCapability;
import com.ovanth.service.model.AiTaskRequest;

/**
 * 能力执行器 SPI（设计 §7.2 / §10.1）。按 {@link CapabilityKind} 分流执行策略。
 * 由 {@link CapabilityExecutorRegistry} 按 {@link #kind()} 派发。
 */
public interface CapabilityExecutor {

    CapabilityKind kind();

    /** 生成执行计划：告诉 AgentRunner 该怎么跑，以及是否发生了降级。 */
    ExecutionPlan plan(ResolvedCapability capability, AiTaskRequest request);
}
