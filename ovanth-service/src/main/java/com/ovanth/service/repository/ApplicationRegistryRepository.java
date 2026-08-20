package com.ovanth.service.repository;

import com.ovanth.service.model.ApplicationRegistry;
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
public class ApplicationRegistryRepository {

    private static final String TABLE = "ovanth.application_registry";
    private final JdbcTemplate jdbc;

    public ApplicationRegistryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<ApplicationRegistry> list(String tenantId) {
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? ORDER BY updated_at DESC",
                rowMapper(), tenantId);
    }

    public Optional<ApplicationRegistry> find(String tenantId, String applicationId) {
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? AND application_id = ?",
                        rowMapper(), tenantId, applicationId)
                .stream()
                .findFirst();
    }

    /** 按 (tenant_id, application_id) upsert；description/owner 留空时保留原值。 */
    public void upsert(String tenantId, String applicationId, String name, String description,
                       String owner, String status) {
        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + TABLE + " WHERE tenant_id = ? AND application_id = ?",
                Integer.class, tenantId, applicationId);
        if (existing != null && existing > 0) {
            jdbc.update("UPDATE " + TABLE + " " +
                            "SET name = ?, description = COALESCE(?, description), " +
                            "owner = COALESCE(?, owner), status = ?, updated_at = CURRENT_TIMESTAMP " +
                            "WHERE tenant_id = ? AND application_id = ?",
                    name, description, owner, status, tenantId, applicationId);
        } else {
            jdbc.update("INSERT INTO " + TABLE + " " +
                            "(tenant_id, application_id, name, description, owner, status, updated_at) " +
                            "VALUES (?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                    tenantId, applicationId, name, description, owner, status);
        }
    }

    public void deactivate(String tenantId, String applicationId) {
        jdbc.update("UPDATE " + TABLE + " SET status = 'INACTIVE', updated_at = CURRENT_TIMESTAMP " +
                "WHERE tenant_id = ? AND application_id = ?", tenantId, applicationId);
    }

    private RowMapper<ApplicationRegistry> rowMapper() {
        return (rs, rowNum) -> {
            ApplicationRegistry r = new ApplicationRegistry();
            r.setId(rs.getLong("id"));
            r.setTenantId(rs.getString("tenant_id"));
            r.setApplicationId(rs.getString("application_id"));
            r.setName(rs.getString("name"));
            r.setDescription(rs.getString("description"));
            r.setOwner(rs.getString("owner"));
            r.setStatus(rs.getString("status"));
            r.setCreatedAt(rs.getObject("created_at", OffsetDateTime.class));
            r.setUpdatedAt(rs.getObject("updated_at", OffsetDateTime.class));
            return r;
        };
    }
}
