package com.ovanth.service.model;

import java.time.OffsetDateTime;

/**
 * 业务线注册表实体：显式登记接入 ovanth 平台的业务应用（如 ourAccurateTest）。
 * 对应表 ovanth.application_registry（迁移 V11）。
 */
public class ApplicationRegistry {

    private Long id;
    private String tenantId;
    private String applicationId;
    private String name;
    private String description;
    private String owner;
    private String status;
    private String token;
    /** 业务线每日 token 配额（null = 使用全局默认配额）。 */
    private Long dailyQuotaTokens;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

    public String getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(String applicationId) {
        this.applicationId = applicationId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getOwner() {
        return owner;
    }

    public void setOwner(String owner) {
        this.owner = owner;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public Long getDailyQuotaTokens() {
        return dailyQuotaTokens;
    }

    public void setDailyQuotaTokens(Long dailyQuotaTokens) {
        this.dailyQuotaTokens = dailyQuotaTokens;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(OffsetDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
