package com.ovanth.service.capability.exec;

import java.util.List;

/**
 * 执行计划（设计 §7.2）：告诉 AgentRunner 该怎么跑，以及是否发生了降级。
 * 降级信息随任务响应 metadata 返回，控制台可见。
 */
public record ExecutionPlan(
        String systemPrompt,
        List<String> declaredTools,
        boolean degraded,
        String degradeReason) {

    public static ExecutionPlan normal(String systemPrompt) {
        return new ExecutionPlan(systemPrompt, List.of(), false, null);
    }

    public static ExecutionPlan degraded(String systemPrompt, List<String> declaredTools, String reason) {
        return new ExecutionPlan(systemPrompt, declaredTools, true, reason);
    }
}
