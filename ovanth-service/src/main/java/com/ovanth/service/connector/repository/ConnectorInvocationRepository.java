package com.ovanth.service.connector.repository;

import com.ovanth.service.connector.domain.ConnectorInvocation;
import com.ovanth.service.platform.tenant.RequestScope;
import com.ovanth.service.platform.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;

@Repository
@SuppressWarnings({"SqlResolve", "SqlNoDataSourceInspection"})
public class ConnectorInvocationRepository {

    private static final String TABLE = "ovanth.connector_invocation";

    private final JdbcTemplate jdbc;

    public ConnectorInvocationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void create(ConnectorInvocation invocation) {
        RequestScope scope = TenantContext.current();
        invocation.setTenantId(scope.tenantId());
        jdbc.update(
                "INSERT INTO " + TABLE + " " +
                        "(tenant_id, connector_id, invocation_id, range_json, external_version, status, item_count, source) " +
                        "VALUES (?, ?, ?, ?, ?, 'SUCCESS', 0, ?)",
                invocation.getTenantId(), invocation.getConnectorId(), invocation.getInvocationId(),
                invocation.getRangeJson(), invocation.getExternalVersion(),
                invocation.getSource());
    }

    public void finish(String invocationId, String status, int itemCount, String error) {
        RequestScope scope = TenantContext.current();
        jdbc.update(
                "UPDATE " + TABLE + " SET status = ?, item_count = ?, error = ?, finished_at = CURRENT_TIMESTAMP " +
                        "WHERE tenant_id = ? AND invocation_id = ?",
                status, itemCount, error, scope.tenantId(), invocationId);
    }

    public List<ConnectorInvocation> listRecent(int limit) {
        RequestScope scope = TenantContext.current();
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? ORDER BY started_at DESC LIMIT ?",
                rowMapper(), scope.tenantId(), limit);
    }

    public List<ConnectorInvocation> listByConnector(String connectorId, int limit) {
        RequestScope scope = TenantContext.current();
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? AND connector_id = ? ORDER BY started_at DESC LIMIT ?",
                rowMapper(), scope.tenantId(), connectorId, limit);
    }

    private RowMapper<ConnectorInvocation> rowMapper() {
        return (rs, rowNum) -> mapRow(rs);
    }

    private ConnectorInvocation mapRow(ResultSet rs) throws SQLException {
        ConnectorInvocation inv = new ConnectorInvocation();
        inv.setId(rs.getLong("id"));
        inv.setTenantId(rs.getString("tenant_id"));
        inv.setConnectorId(rs.getString("connector_id"));
        inv.setInvocationId(rs.getString("invocation_id"));
        inv.setRangeJson(rs.getString("range_json"));
        inv.setExternalVersion(rs.getString("external_version"));
        inv.setStatus(rs.getString("status"));
        inv.setItemCount(rs.getInt("item_count"));
        inv.setError(rs.getString("error"));
        inv.setSource(rs.getString("source"));
        inv.setStartedAt(offset(rs, "started_at"));
        inv.setFinishedAt(offset(rs, "finished_at"));
        return inv;
    }

    private OffsetDateTime offset(ResultSet rs, String col) throws SQLException {
        return rs.getObject(col, OffsetDateTime.class);
    }
}
