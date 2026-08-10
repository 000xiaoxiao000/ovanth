package com.ovanth.service.capability.domain.exception;

/** 能力尚无已发布的当前版本（current_version_id 为 NULL），不再静默兜底（409 CAPABILITY_NOT_PUBLISHED_CONFLICT）。 */
public class CapabilityNotPublishedException extends RuntimeException {

    public CapabilityNotPublishedException(String skillKey) {
        super("capability has no published current version: " + skillKey);
    }
}
