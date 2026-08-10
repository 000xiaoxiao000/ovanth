package com.ovanth.service.capability.repository;

import com.ovanth.service.capability.domain.CapabilityBinding;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 能力绑定仓储（设计 §10.1 / §7.1）。操作换名后的 {@code ovanth.ai_skill_binding}（V9 影子表换名）。
 * intent 为 NOT NULL DEFAULT ''（修复 P9）。
 */
@Repository
@SuppressWarnings({"SqlResolve", "SqlNoDataSourceInspection"})
public class CapabilityBindingRepository {

    private static final String TABLE = "ovanth.ai_skill_binding";

    private final JdbcTemplate jdbc;

    public CapabilityBindingRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<CapabilityBinding> list(String tenantId, String applicationId) {
        if (!StringUtils.hasText(applicationId)) {
            return List.of();
        }
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? AND application_id = ? " +
                "ORDER BY priority, id", this::mapBinding, tenantId, applicationId.trim());
    }

    /**
     * 四级优先级解析（设计 §7.1）：(app,intent) > (app,'') > ('*',intent) > ('*','')，
     * 同层按 priority ASC, id ASC。单条 SQL，PG/H2 通吃。
     * intent 入参为空时传 {@code ''}，条件自然退化为 {@code intent = ''}。
     */
    public Optional<CapabilityBinding> resolveBest(String tenantId, String applicationId, String intent) {
        if (!StringUtils.hasText(applicationId)) {
            return Optional.empty();
        }
        String app = applicationId.trim();
        String intentValue = StringUtils.hasText(intent) ? intent.trim() : "";
        return jdbc.query("SELECT * FROM " + TABLE + " " +
                        "WHERE tenant_id = ? AND enabled = TRUE " +
                        "AND (application_id = ? OR application_id = '*') " +
                        "AND (intent = ? OR intent = '') " +
                        "ORDER BY CASE WHEN application_id = ? THEN 0 ELSE 1 END, " +
                        "         CASE WHEN intent = ? THEN 0 ELSE 1 END, " +
                        "         priority, id " +
                        "LIMIT 1",
                this::mapBinding, tenantId, app, intentValue, app, intentValue)
                .stream().findFirst();
    }

    public void upsert(String tenantId, CapabilityBinding b) {
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM " + TABLE + " " +
                        "WHERE tenant_id = ? AND application_id = ? AND intent = ? AND skill_key = ?",
                Integer.class, tenantId, b.applicationId(), emptyToEmpty(b.intent()), b.skillKey());
        if (existing != null && existing > 0) {
            jdbc.update("UPDATE " + TABLE + " " +
                            "SET enabled = ?, priority = ?, bind_config = ?, updated_at = CURRENT_TIMESTAMP " +
                            "WHERE tenant_id = ? AND application_id = ? AND intent = ? AND skill_key = ?",
                    b.enabled(), b.priority(), b.bindConfig(),
                    tenantId, b.applicationId(), emptyToEmpty(b.intent()), b.skillKey());
        } else {
            jdbc.update("INSERT INTO " + TABLE + " " +
                            "(tenant_id, application_id, intent, skill_key, enabled, priority, bind_config, updated_at) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                    tenantId, b.applicationId(), emptyToEmpty(b.intent()), b.skillKey(),
                    b.enabled(), b.priority(), b.bindConfig());
        }
    }

    public void delete(String tenantId, long id) {
        jdbc.update("DELETE FROM " + TABLE + " WHERE tenant_id = ? AND id = ?", tenantId, id);
    }

    private String emptyToEmpty(String value) {
        return StringUtils.hasText(value) ? value.trim() : "";
    }

    private CapabilityBinding mapBinding(ResultSet rs, int rowNum) throws SQLException {
        return new CapabilityBinding(
                rs.getLong("id"),
                rs.getString("tenant_id"),
                rs.getString("application_id"),
                rs.getString("intent"),
                rs.getString("skill_key"),
                rs.getBoolean("enabled"),
                rs.getInt("priority"),
                rs.getString("bind_config"),
                getOffsetDateTime(rs, "created_at"),
                getOffsetDateTime(rs, "updated_at"));
    }

    private OffsetDateTime getOffsetDateTime(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class);
    }
}
