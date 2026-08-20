package com.ovanth.service.connector.domain;

import java.time.OffsetDateTime;

/**
 * 连接器调用历史（一次 invoke 一行）。审计/排错用。
 */
public class ConnectorInvocation {

    private Long id;
    private String tenantId;
    private String connectorId;
    private String invocationId;
    private String rangeJson;
    private String externalVersion;
    /** SUCCESS / FAILED / PARTIAL — 数据库 CHECK 与之同步。 */
    private String status;
    private int itemCount;
    private String error;
    private String source;
    private OffsetDateTime startedAt;
    private OffsetDateTime finishedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getConnectorId() { return connectorId; }
    public void setConnectorId(String connectorId) { this.connectorId = connectorId; }
    public String getInvocationId() { return invocationId; }
    public void setInvocationId(String invocationId) { this.invocationId = invocationId; }
    public String getRangeJson() { return rangeJson; }
    public void setRangeJson(String rangeJson) { this.rangeJson = rangeJson; }
    public String getExternalVersion() { return externalVersion; }
    public void setExternalVersion(String externalVersion) { this.externalVersion = externalVersion; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public int getItemCount() { return itemCount; }
    public void setItemCount(int itemCount) { this.itemCount = itemCount; }
    public String getError() { return error; }
    public void setError(String error) { this.error = error; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public OffsetDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(OffsetDateTime startedAt) { this.startedAt = startedAt; }
    public OffsetDateTime getFinishedAt() { return finishedAt; }
    public void setFinishedAt(OffsetDateTime finishedAt) { this.finishedAt = finishedAt; }
}
