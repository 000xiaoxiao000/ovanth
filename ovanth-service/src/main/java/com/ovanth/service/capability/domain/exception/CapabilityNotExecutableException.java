package com.ovanth.service.capability.domain.exception;

/** 能力类型当前不可执行（422 CAPABILITY_NOT_EXECUTABLE），例如 flow-strategy=REJECT 时的 FLOW 能力。 */
public class CapabilityNotExecutableException extends RuntimeException {

    private final String reason;

    public CapabilityNotExecutableException(String skillKey, String reason) {
        super("capability not executable: " + skillKey + " (" + reason + ")");
        this.reason = reason;
    }

    public String reason() {
        return reason;
    }
}
