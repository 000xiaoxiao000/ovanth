package com.ovanth.service.capability.domain.exception;

/** 指定版本不存在或已归档（404 VERSION_NOT_FOUND）。 */
public class VersionNotFoundException extends RuntimeException {

    public VersionNotFoundException(String skillKey, String version) {
        super("capability version not found: " + skillKey + "@" + version);
    }
}
