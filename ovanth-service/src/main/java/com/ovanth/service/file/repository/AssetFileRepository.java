package com.ovanth.service.file.repository;

import com.ovanth.service.file.domain.AssetFile;
import com.ovanth.service.file.domain.FileStatus;
import com.ovanth.service.file.domain.StorageRef;
import com.ovanth.service.file.dto.FileUpdateRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 文件元数据仓储（设计 §10.1）。只操作 {@code ovanth.ai_file}，SQL 全部集中于此。
 * 所有查询过滤 {@code status = 'ACTIVE'}（两阶段落库，PENDING/DELETED 对用户不可见）。
 */
@Repository
@SuppressWarnings({"SqlResolve", "SqlNoDataSourceInspection"})
public class AssetFileRepository {

    private static final String TABLE = "ovanth.ai_file";

    private final JdbcTemplate jdbc;

    public AssetFileRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<AssetFile> listActive(String tenantId) {
        return jdbc.query("SELECT * FROM " + TABLE + " " +
                "WHERE tenant_id = ? AND status = 'ACTIVE' " +
                "ORDER BY created_at DESC, id DESC", this::mapFile, tenantId);
    }

    public Optional<AssetFile> findActive(String tenantId, String fileId) {
        if (!StringUtils.hasText(fileId)) {
            return Optional.empty();
        }
        return jdbc.query("SELECT * FROM " + TABLE + " " +
                        "WHERE tenant_id = ? AND file_id = ? AND status = 'ACTIVE' LIMIT 1",
                this::mapFile, tenantId, fileId.trim())
                .stream().findFirst();
    }

    /** 两阶段落库第一步：插入 PENDING 行（size 为 0，内容尚未落盘）。 */
    public void insertPending(String tenantId, AssetFile f) {
        jdbc.update("INSERT INTO " + TABLE + " " +
                        "(tenant_id, file_id, original_name, display_name, content_type, size_bytes, " +
                        "storage_type, relative_path, checksum_sha256, status, description, tags, enabled, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, 0, NULL, NULL, NULL, 'PENDING', ?, ?, ?, CURRENT_TIMESTAMP)",
                tenantId,
                f.fileId(),
                f.originalName(),
                f.displayName(),
                f.contentType(),
                f.description(),
                f.tags(),
                f.enabled());
    }

    /** 两阶段落库第二步：写盘成功后标记 ACTIVE，写入实测 size + sha256 + 存储坐标。 */
    public void markActive(String tenantId, String fileId, StorageRef ref, long size) {
        jdbc.update("UPDATE " + TABLE + " " +
                        "SET status = 'ACTIVE', storage_type = ?, relative_path = ?, checksum_sha256 = ?, " +
                        "size_bytes = ?, updated_at = CURRENT_TIMESTAMP " +
                        "WHERE tenant_id = ? AND file_id = ? AND status = 'PENDING'",
                ref.storageType(), ref.relativePath(), ref.checksumSha256(), size, tenantId, fileId);
    }

    public void updateMeta(String tenantId, String fileId, FileUpdateRequest req) {
        jdbc.update("UPDATE " + TABLE + " " +
                        "SET display_name = ?, description = ?, tags = ?, enabled = ?, updated_at = CURRENT_TIMESTAMP " +
                        "WHERE tenant_id = ? AND file_id = ? AND status = 'ACTIVE'",
                emptyToNull(req.displayName()),
                emptyToNull(req.description()),
                emptyToNull(req.tags()),
                req.enabled(),
                tenantId,
                fileId);
    }

    /** 删除第一步：标记 DELETED（用户视角已删除）。 */
    public void markDeleted(String tenantId, String fileId) {
        jdbc.update("UPDATE " + TABLE + " " +
                "SET status = 'DELETED', updated_at = CURRENT_TIMESTAMP " +
                "WHERE tenant_id = ? AND file_id = ? AND status = 'ACTIVE'", tenantId, fileId);
    }

    /** 删除第二步/补偿：物理清理行。 */
    public void purge(String tenantId, String fileId) {
        jdbc.update("DELETE FROM " + TABLE + " WHERE tenant_id = ? AND file_id = ?", tenantId, fileId);
    }

    /** 查询任一行（含 PENDING/DELETED），供补偿清理时判断残留。 */
    public Optional<AssetFile> findAny(String tenantId, String fileId) {
        if (!StringUtils.hasText(fileId)) {
            return Optional.empty();
        }
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? AND file_id = ? LIMIT 1",
                        this::mapFile, tenantId, fileId.trim())
                .stream().findFirst();
    }

    private AssetFile mapFile(ResultSet rs, int rowNum) throws SQLException {
        return new AssetFile(
                rs.getLong("id"),
                rs.getString("tenant_id"),
                rs.getString("file_id"),
                rs.getString("original_name"),
                rs.getString("display_name"),
                rs.getString("content_type"),
                rs.getLong("size_bytes"),
                FileStatus.valueOf(rs.getString("status") == null ? "ACTIVE" : rs.getString("status")),
                new StorageRef(
                        rs.getString("storage_type"),
                        rs.getString("relative_path"),
                        rs.getString("checksum_sha256")),
                rs.getString("description"),
                rs.getString("tags"),
                rs.getBoolean("enabled"),
                getOffsetDateTime(rs, "created_at"),
                getOffsetDateTime(rs, "updated_at"));
    }

    private OffsetDateTime getOffsetDateTime(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class);
    }

    private String emptyToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
