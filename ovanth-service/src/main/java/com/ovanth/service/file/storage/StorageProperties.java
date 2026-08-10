package com.ovanth.service.file.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 存储相关配置（设计 §6.2）。前缀 {@code platform.storage}。
 */
@ConfigurationProperties(prefix = "platform.storage")
public class StorageProperties {

    /** 默认写入使用的 provider 类型，对应 {@code ai_file.storage_type}。 */
    private String type = "LOCAL";

    /** 上传大小上限，格式如 20MB / 1GB。空 = 不限制。 */
    private String maxFileSize = "20MB";

    /** 允许的 content-type 白名单，逗号分隔。空 = 不限制。 */
    private String allowedContentTypes = "";

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getMaxFileSize() {
        return maxFileSize;
    }

    public void setMaxFileSize(String maxFileSize) {
        this.maxFileSize = maxFileSize;
    }

    public String getAllowedContentTypes() {
        return allowedContentTypes;
    }

    public void setAllowedContentTypes(String allowedContentTypes) {
        this.allowedContentTypes = allowedContentTypes;
    }
}
