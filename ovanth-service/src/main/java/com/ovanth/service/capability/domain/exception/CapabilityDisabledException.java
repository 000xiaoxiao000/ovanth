package com.ovanth.service.capability.domain.exception;

/** 能力级开关已停用（409 CAPABILITY_DISABLED_CONFLICT）。 */
public class CapabilityDisabledException extends RuntimeException {

    public CapabilityDisabledException(String skillKey) {
        super("capability disabled: " + skillKey);
    }
}
