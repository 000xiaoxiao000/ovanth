package com.ovanth.service.platform.dto;

/**
 * 写操作 ACK 响应（设计 §8.2 / §13：api 层禁止返回 Map，统一返回 dto record）。
 * action 取值：saved / published / archived / deleted / updated / enabled。
 */
public record AckResponse(
        String action,
        boolean ok,
        String skillKey,
        String version,
        String fileId,
        String applicationId,
        Long id,
        Boolean enabled,
        String tenantId,
        String taskId,
        Boolean confirmed) {

    public static AckResponse of(String action) {
        return new AckResponse(action, true, null, null, null, null, null, null, null, null, null);
    }

    public AckResponse withSkillKey(String value) {
        return new AckResponse(action, ok, value, version, fileId, applicationId, id, enabled, tenantId, taskId, confirmed);
    }

    public AckResponse withVersion(String value) {
        return new AckResponse(action, ok, skillKey, value, fileId, applicationId, id, enabled, tenantId, taskId, confirmed);
    }

    public AckResponse withFileId(String value) {
        return new AckResponse(action, ok, skillKey, version, value, applicationId, id, enabled, tenantId, taskId, confirmed);
    }

    public AckResponse withApplicationId(String value) {
        return new AckResponse(action, ok, skillKey, version, fileId, value, id, enabled, tenantId, taskId, confirmed);
    }

    public AckResponse withId(Long value) {
        return new AckResponse(action, ok, skillKey, version, fileId, applicationId, value, enabled, tenantId, taskId, confirmed);
    }

    public AckResponse withEnabled(Boolean value) {
        return new AckResponse(action, ok, skillKey, version, fileId, applicationId, id, value, tenantId, taskId, confirmed);
    }

    public AckResponse withTenantId(String value) {
        return new AckResponse(action, ok, skillKey, version, fileId, applicationId, id, enabled, value, taskId, confirmed);
    }

    public AckResponse withTaskId(String value) {
        return new AckResponse(action, ok, skillKey, version, fileId, applicationId, id, enabled, tenantId, value, confirmed);
    }

    public AckResponse withConfirmed(Boolean value) {
        return new AckResponse(action, ok, skillKey, version, fileId, applicationId, id, enabled, tenantId, taskId, value);
    }
}
