package com.ovanth.service.connector.repository;

import com.ovanth.service.connector.domain.ConnectorConfig;
import com.ovanth.service.connector.domain.ConnectorType;
import com.ovanth.service.platform.tenant.RequestScope;
import com.ovanth.service.platform.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
@SuppressWarnings({"SqlResolve", "SqlNoDataSourceInspection"})
public class ConnectorConfigRepository {

    private static final String TABLE = "ovanth.connector_config";

    private final JdbcTemplate jdbc;

    public ConnectorConfigRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void upsert(ConnectorConfig cfg) {
        RequestScope scope = TenantContext.current();
        cfg.setTenantId(scope.tenantId());
        jdbc.update(
                "INSERT INTO " + TABLE + " " +
                        "(tenant_id, connector_id, connector_type, display_name, config_json, secret_json, enabled, description) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?) " +
                        "ON CONFLICT (tenant_id, connector_id) DO UPDATE SET " +
                        "connector_type = EXCLUDED.connector_type, " +
                        "display_name   = EXCLUDED.display_name, " +
                        "config_json    = EXCLUDED.config_json, " +
                        "secret_json    = COALESCE(EXCLUDED.secret_json, ovanth.connector_config.secret_json), " +
                        "enabled        = EXCLUDED.enabled, " +
                        "description    = EXCLUDED.description, " +
                        "updated_at     = CURRENT_TIMESTAMP",
                cfg.getTenantId(), cfg.getConnectorId(), cfg.getConnectorType().name(),
                cfg.getDisplayName(), cfg.getConfigJson(), cfg.getSecretJson(),
                cfg.isEnabled(), cfg.getDescription());
    }

    /** 传 null 表示不修改 secret（保留旧值）。 */
    public void update(String connectorId, ConnectorType type, String displayName,
                       String configJson, String secretJsonOrNull, Boolean enabled, String description) {
        RequestScope scope = TenantContext.current();
        jdbc.update(
                "UPDATE " + TABLE + " SET " +
                        "connector_type = COALESCE(?, connector_type), " +
                        "display_name   = COALESCE(?, display_name), " +
                        "config_json    = COALESCE(?, config_json), " +
                        "secret_json    = COALESCE(?, secret_json), " +
                        "enabled        = COALESCE(?, enabled), " +
                        "description    = COALESCE(?, description), " +
                        "updated_at     = CURRENT_TIMESTAMP " +
                        "WHERE tenant_id = ? AND connector_id = ?",
                type == null ? null : type.name(),
                displayName, configJson, secretJsonOrNull,
                enabled, description,
                scope.tenantId(), connectorId);
    }

    public Optional<ConnectorConfig> findById(String connectorId) {
        RequestScope scope = TenantContext.current();
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? AND connector_id = ?",
                        rowMapper(), scope.tenantId(), connectorId)
                .stream().findFirst();
    }

    public List<ConnectorConfig> listAll() {
        RequestScope scope = TenantContext.current();
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? ORDER BY connector_type, connector_id",
                rowMapper(), scope.tenantId());
    }

    public List<ConnectorConfig> listEnabledByType(ConnectorType type) {
        RequestScope scope = TenantContext.current();
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? AND connector_type = ? AND enabled = TRUE ORDER BY connector_id",
                rowMapper(), scope.tenantId(), type.name());
    }

    public int delete(String connectorId) {
        RequestScope scope = TenantContext.current();
        return jdbc.update("DELETE FROM " + TABLE + " WHERE tenant_id = ? AND connector_id = ?",
                scope.tenantId(), connectorId);
    }

    private RowMapper<ConnectorConfig> rowMapper() {
        return (rs, rowNum) -> mapRow(rs);
    }

    private ConnectorConfig mapRow(ResultSet rs) throws SQLException {
        ConnectorConfig cfg = new ConnectorConfig();
        cfg.setId(rs.getLong("id"));
        cfg.setTenantId(rs.getString("tenant_id"));
        cfg.setConnectorId(rs.getString("connector_id"));
        cfg.setConnectorType(ConnectorType.valueOf(rs.getString("connector_type")));
        cfg.setDisplayName(rs.getString("display_name"));
        cfg.setConfigJson(rs.getString("config_json"));
        cfg.setSecretJson(rs.getString("secret_json"));
        cfg.setEnabled(rs.getBoolean("enabled"));
        cfg.setDescription(rs.getString("description"));
        cfg.setCreatedAt(offset(rs, "created_at"));
        cfg.setUpdatedAt(offset(rs, "updated_at"));
        return cfg;
    }

    private OffsetDateTime offset(ResultSet rs, String col) throws SQLException {
        return rs.getObject(col, OffsetDateTime.class);
    }
}
