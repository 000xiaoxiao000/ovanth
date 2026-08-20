package com.ovanth.service.connector.domain;

import java.time.OffsetDateTime;

/**
 * 租户级连接器配置（凭证托管在 ovanth）。
 * secretJson 加密存, 列表接口不回传；configJson 明文（如 URL、projectKey、Git 默认分支等非敏感配置）。
 */
public class ConnectorConfig {

    private Long id;
    private String tenantId;
    private String connectorId;
    private ConnectorType connectorType;
    private String displayName;
    /** 非敏感配置 JSON。 */
    private String configJson;
    /** 加密后的敏感配置 JSON。 */
    private String secretJson;
    private boolean enabled;
    private String description;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getConnectorId() { return connectorId; }
    public void setConnectorId(String connectorId) { this.connectorId = connectorId; }
    public ConnectorType getConnectorType() { return connectorType; }
    public void setConnectorType(ConnectorType connectorType) { this.connectorType = connectorType; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getConfigJson() { return configJson; }
    public void setConfigJson(String configJson) { this.configJson = configJson; }
    public String getSecretJson() { return secretJson; }
    public void setSecretJson(String secretJson) { this.secretJson = secretJson; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
}
