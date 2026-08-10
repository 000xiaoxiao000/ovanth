package com.ovanth.service.capability.exec;

import com.ovanth.service.capability.domain.CapabilityKind;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 执行器注册表（设计 §10.1）。按 {@link CapabilityKind} 派发。
 */
@Component
public class CapabilityExecutorRegistry {

    private final Map<CapabilityKind, CapabilityExecutor> executors = new EnumMap<>(CapabilityKind.class);

    public CapabilityExecutorRegistry(List<CapabilityExecutor> executorList) {
        for (CapabilityExecutor executor : executorList) {
            executors.put(executor.kind(), executor);
        }
    }

    public CapabilityExecutor forKind(CapabilityKind kind) {
        if (kind == null) {
            throw new IllegalArgumentException("capability kind is required");
        }
        CapabilityExecutor executor = executors.get(kind);
        if (executor == null) {
            throw new IllegalStateException("no executor registered for kind: " + kind);
        }
        return executor;
    }
}
