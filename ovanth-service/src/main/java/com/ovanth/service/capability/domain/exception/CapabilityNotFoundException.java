package com.ovanth.service.capability.domain.exception;

/** 能力主档不存在（404 CAPABILITY_NOT_FOUND）。 */
public class CapabilityNotFoundException extends RuntimeException {

    public CapabilityNotFoundException(String skillKey) {
        super("capability not found: " + skillKey);
    }
}
