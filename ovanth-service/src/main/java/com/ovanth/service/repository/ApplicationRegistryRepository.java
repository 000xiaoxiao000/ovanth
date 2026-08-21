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

    /** 按 (tenant_id, application_id) upsert 元数据；不触碰 token 字段，避免误吊销已有凭证。 */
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

    /**
     * 业务线主动注册 / 重新注册：写入元数据并（重新）签发 token 摘要，状态置为 ACTIVE。
     * 用于 /api/ai/register 与控制台「重置令牌」。
     */
    public void register(String tenantId, String applicationId, String name, String description,
                         String owner, String tokenHash) {
        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + TABLE + " WHERE tenant_id = ? AND application_id = ?",
                Integer.class, tenantId, applicationId);
        if (existing != null && existing > 0) {
            jdbc.update("UPDATE " + TABLE + " " +
                            "SET name = COALESCE(?, name), description = COALESCE(?, description), " +
                            "owner = COALESCE(?, owner), status = 'ACTIVE', token = ?, updated_at = CURRENT_TIMESTAMP " +
                            "WHERE tenant_id = ? AND application_id = ?",
                    name, description, owner, tokenHash, tenantId, applicationId);
        } else {
            jdbc.update("INSERT INTO " + TABLE + " " +
                            "(tenant_id, application_id, name, description, owner, status, token, updated_at) " +
                            "VALUES (?, ?, ?, ?, ?, 'ACTIVE', ?, CURRENT_TIMESTAMP)",
                    tenantId, applicationId, name, description, owner, tokenHash);
        }
    }

    /** 重置令牌：生成新 token 摘要并恢复 ACTIVE。 */
    public void rotateToken(String tenantId, String applicationId, String tokenHash) {
        jdbc.update("UPDATE " + TABLE + " SET token = ?, status = 'ACTIVE', updated_at = CURRENT_TIMESTAMP " +
                "WHERE tenant_id = ? AND application_id = ?", tokenHash, tenantId, applicationId);
    }

    /** 吊销令牌：清空 token，调用方后续请求将被拒绝（恢复需重新注册 / 重置）。 */
    public void revokeToken(String tenantId, String applicationId) {
        jdbc.update("UPDATE " + TABLE + " SET token = NULL, updated_at = CURRENT_TIMESTAMP " +
                "WHERE tenant_id = ? AND application_id = ?", tenantId, applicationId);
    }

    public void deactivate(String tenantId, String applicationId) {
        jdbc.update("UPDATE " + TABLE + " SET status = 'INACTIVE', updated_at = CURRENT_TIMESTAMP " +
                "WHERE tenant_id = ? AND application_id = ?", tenantId, applicationId);
    }

    /**
     * 沙箱模式（SANDBOX）下，未注册业务线被放行时惰性建一条状态为 SANDBOX 的占位行，
     * 用于控制台可见其调用与计量；仅在不存在时插入，不覆盖已有记录。
     */
    public void ensureSandboxRow(String tenantId, String applicationId) {
        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + TABLE + " WHERE tenant_id = ? AND application_id = ?",
                Integer.class, tenantId, applicationId);
        if (existing != null && existing > 0) {
            return;
        }
        jdbc.update("INSERT INTO " + TABLE + " "
                        + "(tenant_id, application_id, name, description, owner, status, updated_at) "
                        + "VALUES (?, ?, ?, ?, NULL, 'SANDBOX', CURRENT_TIMESTAMP)",
                tenantId, applicationId, applicationId, "sandbox auto-created");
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
            r.setToken(rs.getString("token"));
            long quota = rs.getLong("daily_quota_tokens");
            r.setDailyQuotaTokens(rs.wasNull() ? null : quota);
            r.setCreatedAt(rs.getObject("created_at", OffsetDateTime.class));
            r.setUpdatedAt(rs.getObject("updated_at", OffsetDateTime.class));
            return r;
        };
    }
}
