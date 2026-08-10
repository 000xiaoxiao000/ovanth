package com.ovanth.service.capability.repository;

import com.ovanth.service.capability.domain.CapabilityVersion;
import com.ovanth.service.capability.domain.VersionSource;
import com.ovanth.service.capability.domain.VersionStatus;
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
 * 能力版本仓储（设计 §10.1）。操作 {@code ovanth.ai_skill_version}。
 * 版本内容准不可变：PUBLISHED 后禁止 updateContent（服务层强制）。
 */
@Repository
@SuppressWarnings({"SqlResolve", "SqlNoDataSourceInspection"})
public class CapabilityVersionRepository {

    private static final String TABLE = "ovanth.ai_skill_version";

    private final JdbcTemplate jdbc;

    public CapabilityVersionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<CapabilityVersion> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE id = ? LIMIT 1", this::mapVersion, id)
                .stream().findFirst();
    }

    public Optional<CapabilityVersion> findBySkillAndVersion(Long skillId, String version) {
        if (skillId == null || !StringUtils.hasText(version)) {
            return Optional.empty();
        }
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE skill_id = ? AND version = ? LIMIT 1",
                        this::mapVersion, skillId, version.trim())
                .stream().findFirst();
    }

    public List<CapabilityVersion> listBySkill(Long skillId) {
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE skill_id = ? " +
                "ORDER BY CASE status WHEN 'PUBLISHED' THEN 0 WHEN 'DRAFT' THEN 1 ELSE 2 END, published_at DESC NULLS LAST, id DESC",
                this::mapVersion, skillId);
    }

    /**
     * 版本列表 + 源文件是否存在标记（设计 §4.2.2 / §8.2 的 sourceFileMissing）。
     * 通过 SQL 层 LEFT JOIN ai_file 判断（弱引用，无 FK），不在 Java 层引入 file 包依赖
     * （设计 §3.3：capability 包禁止 import file 包）。
     */
    public List<VersionWithSourceFlag> listBySkillWithSourceFlag(Long skillId) {
        return jdbc.query("SELECT v.*, (f.id IS NULL) AS source_missing " +
                        "FROM ovanth.ai_skill_version v " +
                        "LEFT JOIN ovanth.ai_file f ON f.file_id = v.source_file_id " +
                        "  AND f.tenant_id = v.tenant_id AND f.status = 'ACTIVE' " +
                        "WHERE v.skill_id = ? " +
                        "ORDER BY CASE v.status WHEN 'PUBLISHED' THEN 0 WHEN 'DRAFT' THEN 1 ELSE 2 END, " +
                        "         v.published_at DESC NULLS LAST, v.id DESC",
                (rs, rowNum) -> new VersionWithSourceFlag(
                        mapVersion(rs, rowNum),
                        rs.getBoolean("source_missing")),
                skillId);
    }

    /** 版本 + 源文件缺失标记。 */
    public record VersionWithSourceFlag(CapabilityVersion version, boolean sourceFileMissing) {
    }

    public List<CapabilityVersion> listBySourceFile(String tenantId, String fileId) {
        if (!StringUtils.hasText(fileId)) {
            return List.of();
        }
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? AND source_file_id = ? " +
                "ORDER BY created_at DESC, id DESC", this::mapVersion, tenantId, fileId.trim());
    }

    public Long insert(CapabilityVersion v) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO " + TABLE + " " +
                            "(tenant_id, skill_id, version, status, instruction, tool_policy, flow_config, " +
                            "change_note, source_type, source_file_id, source_digest, updated_at) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, v.tenantId());
            ps.setLong(2, v.skillId());
            ps.setString(3, v.version());
            ps.setString(4, v.status() == null ? VersionStatus.DRAFT.name() : v.status().name());
            ps.setString(5, v.instruction());
            ps.setString(6, v.toolPolicy());
            ps.setString(7, v.flowConfig());
            ps.setString(8, v.changeNote() == null ? null : v.changeNote());
            ps.setString(9, v.sourceType() == null ? VersionSource.MANUAL.name() : v.sourceType().name());
            ps.setString(10, v.sourceFileId());
            ps.setString(11, v.sourceDigest());
            return ps;
        }, keyHolder);
        return CapabilityRepository.extractGeneratedId(keyHolder, "version insert returned no key");
    }

    public void updateContent(CapabilityVersion v) {
        jdbc.update("UPDATE " + TABLE + " " +
                        "SET instruction = ?, tool_policy = ?, flow_config = ?, change_note = ?, updated_at = CURRENT_TIMESTAMP " +
                        "WHERE id = ?",
                v.instruction(), v.toolPolicy(), v.flowConfig(), v.changeNote(), v.id());
    }

    public void updateStatus(Long id, VersionStatus status) {
        if (status == VersionStatus.PUBLISHED) {
            jdbc.update("UPDATE " + TABLE + " SET status = ?, published_at = CURRENT_TIMESTAMP, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
                    status.name(), id);
        } else {
            jdbc.update("UPDATE " + TABLE + " SET status = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
                    status.name(), id);
        }
    }

    private CapabilityVersion mapVersion(ResultSet rs, int rowNum) throws SQLException {
        return new CapabilityVersion(
                rs.getLong("id"),
                rs.getString("tenant_id"),
                rs.getLong("skill_id"),
                rs.getString("version"),
                VersionStatus.valueOf(rs.getString("status")),
                rs.getString("instruction"),
                rs.getString("tool_policy"),
                rs.getString("flow_config"),
                rs.getString("change_note"),
                VersionSource.valueOf(rs.getString("source_type")),
                rs.getString("source_file_id"),
                rs.getString("source_digest"),
                getOffsetDateTime(rs, "created_at"),
                getOffsetDateTime(rs, "updated_at"),
                getOffsetDateTime(rs, "published_at"));
    }

    private OffsetDateTime getOffsetDateTime(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class);
    }
}
