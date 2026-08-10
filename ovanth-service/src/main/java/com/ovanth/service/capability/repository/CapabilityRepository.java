package com.ovanth.service.capability.repository;

import com.ovanth.service.capability.domain.Capability;
import com.ovanth.service.capability.domain.CapabilityKind;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 能力主档仓储（设计 §10.1）。操作换名后的 {@code ovanth.ai_skill}（V9 影子表换名）。
 */
@Repository
@SuppressWarnings({"SqlResolve", "SqlNoDataSourceInspection"})
public class CapabilityRepository {

    private static final String TABLE = "ovanth.ai_skill";

    private final JdbcTemplate jdbc;

    public CapabilityRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Capability> findByKey(String tenantId, String skillKey) {
        if (!StringUtils.hasText(skillKey)) {
            return Optional.empty();
        }
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? AND skill_key = ? LIMIT 1",
                        this::mapCapability, tenantId, skillKey.trim())
                .stream().findFirst();
    }

    public List<Capability> listByTenant(String tenantId) {
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? ORDER BY skill_key",
                this::mapCapability, tenantId);
    }

    public Long insert(String tenantId, Capability c) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO " + TABLE + " " +
                            "(tenant_id, skill_key, skill_name, skill_type, description, enabled, updated_at) " +
                            "VALUES (?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, tenantId);
            ps.setString(2, c.skillKey());
            ps.setString(3, c.skillName());
            ps.setString(4, c.skillType() == null ? CapabilityKind.PROMPT.name() : c.skillType().name());
            ps.setString(5, c.description());
            ps.setBoolean(6, c.enabled());
            return ps;
        }, keyHolder);
        return extractGeneratedId(keyHolder, "capability insert returned no key: " + c.skillKey());
    }

    /**
     * H2 在 RETURN_GENERATED_KEYS 时会把所有带默认值的列（id/created_at/updated_at）都返回，
     * 直接 getKey() 会抛「multiple keys」；PG 只返回 id。这里统一从 keyList 提取 id 列。
     */
    static Long extractGeneratedId(KeyHolder keyHolder, String errorMessage) {
        List<java.util.Map<String, Object>> keys = keyHolder.getKeyList();
        if (keys == null || keys.isEmpty()) {
            throw new IllegalStateException(errorMessage);
        }
        Object id = keys.get(0).get("id");
        if (id == null) {
            id = keys.get(0).get("ID");
        }
        if (id instanceof Number number) {
            return number.longValue();
        }
        throw new IllegalStateException(errorMessage);
    }

    public void updateMeta(String tenantId, Capability c) {
        jdbc.update("UPDATE " + TABLE + " " +
                        "SET skill_name = ?, skill_type = ?, description = ?, enabled = ?, updated_at = CURRENT_TIMESTAMP " +
                        "WHERE tenant_id = ? AND skill_key = ?",
                c.skillName(),
                c.skillType() == null ? CapabilityKind.PROMPT.name() : c.skillType().name(),
                c.description(),
                c.enabled(),
                tenantId,
                c.skillKey());
    }

    public void updateCurrentVersion(String tenantId, String skillKey, Long versionId) {
        jdbc.update("UPDATE " + TABLE + " SET current_version_id = ?, updated_at = CURRENT_TIMESTAMP " +
                "WHERE tenant_id = ? AND skill_key = ?", versionId, tenantId, skillKey);
    }

    public void deleteByKey(String tenantId, String skillKey) {
        jdbc.update("DELETE FROM " + TABLE + " WHERE tenant_id = ? AND skill_key = ?", tenantId, skillKey);
    }

    private Capability mapCapability(ResultSet rs, int rowNum) throws SQLException {
        return new Capability(
                rs.getLong("id"),
                rs.getString("tenant_id"),
                rs.getString("skill_key"),
                rs.getString("skill_name"),
                CapabilityKind.valueOf(rs.getString("skill_type")),
                rs.getString("description"),
                rs.getBoolean("enabled"),
                getLong(rs, "current_version_id"),
                getOffsetDateTime(rs, "created_at"),
                getOffsetDateTime(rs, "updated_at"));
    }

    private Long getLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private OffsetDateTime getOffsetDateTime(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class);
    }
}
