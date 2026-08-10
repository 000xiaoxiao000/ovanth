package com.ovanth.service.capability.domain;

/**
 * 解析结果（设计 §7.1 / §10.1）。由四级优先级链产生；binding 在显式指定 skillKey 时为 null。
 */
public record ResolvedCapability(
        Capability capability,
        CapabilityVersion version,
        CapabilityBinding binding) {

    public CapabilityKind kind() {
        return capability == null ? null : capability.skillType();
    }

    public String skillKey() {
        return capability == null ? null : capability.skillKey();
    }

    public String skillVersion() {
        return version == null ? null : version.version();
    }

    public String skillName() {
        return capability == null ? null : capability.skillName();
    }
}
