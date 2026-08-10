package com.ovanth.service.capability.dto;

import com.ovanth.service.capability.domain.CapabilityKind;

/**
 * /api/ai/capabilities/resolve 响应（设计 §8.2）。resolved=false 表示无绑定命中（走裸 prompt）。
 */
public record ResolveResponse(
        boolean resolved,
        String tenantId,
        String skillKey,
        String skillName,
        CapabilityKind skillType,
        String skillVersion,
        String description,
        String applicationId,
        String intent) {

    public static ResolveResponse unresolved(String tenantId) {
        return new ResolveResponse(false, tenantId, null, null, null, null, null, null, null);
    }
}
