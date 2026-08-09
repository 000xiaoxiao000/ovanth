package com.aiplatform.service.repository;

import com.aiplatform.service.model.AiFile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
@SuppressWarnings({"SqlResolve", "SqlNoDataSourceInspection"})
public class AiFileRepository {

    private static final String FILE_TABLE = "ai_platform.ai_file";

    private final JdbcTemplate jdbc;

    public AiFileRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<AiFile> listFiles(String tenantId) {
        return jdbc.query("SELECT * FROM " + FILE_TABLE + " WHERE tenant_id = ? ORDER BY updated_at DESC, id DESC",
                this::mapFile, tenantId);
    }

    public Optional<AiFile> findByFileId(String tenantId, String fileId) {
        if (!StringUtils.hasText(fileId)) {
            return Optional.empty();
        }
        return jdbc.query("SELECT * FROM " + FILE_TABLE + " WHERE tenant_id = ? AND file_id = ? LIMIT 1",
                        this::mapFile, tenantId, fileId.trim())
                .stream().findFirst();
    }

    public void insert(String tenantId, FileCommand command) {
        jdbc.update("INSERT INTO " + FILE_TABLE + " " +
                        "(tenant_id, file_id, original_name, display_name, content_type, size_bytes, storage_path, description, tags, enabled, uploaded_at, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                tenantId,
                command.fileId(),
                command.originalName(),
                command.displayName(),
                command.contentType(),
                command.sizeBytes(),
                command.storagePath(),
                command.description(),
                command.tags(),
                command.enabled());
    }

    public void update(String tenantId, String fileId, UpdateCommand command) {
        jdbc.update("UPDATE " + FILE_TABLE + " SET display_name = ?, description = ?, tags = ?, enabled = ?, updated_at = CURRENT_TIMESTAMP " +
                        "WHERE tenant_id = ? AND file_id = ?",
                command.displayName(),
                command.description(),
                command.tags(),
                command.enabled(),
                tenantId,
                fileId);
    }

    public void delete(String tenantId, String fileId) {
        jdbc.update("DELETE FROM " + FILE_TABLE + " WHERE tenant_id = ? AND file_id = ?", tenantId, fileId);
    }

    private AiFile mapFile(ResultSet rs, int rowNum) throws SQLException {
        return new AiFile(
                rs.getLong("id"),
                rs.getString("tenant_id"),
                rs.getString("file_id"),
                rs.getString("original_name"),
                rs.getString("display_name"),
                rs.getString("content_type"),
                rs.getLong("size_bytes"),
                rs.getString("storage_path"),
                rs.getString("description"),
                rs.getString("tags"),
                rs.getBoolean("enabled"),
                getOffsetDateTime(rs, "created_at"),
                getOffsetDateTime(rs, "updated_at"),
                getOffsetDateTime(rs, "uploaded_at"));
    }

    private OffsetDateTime getOffsetDateTime(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class);
    }

    public record FileCommand(
            String fileId,
            String originalName,
            String displayName,
            String contentType,
            long sizeBytes,
            String storagePath,
            String description,
            String tags,
            boolean enabled) {
    }

    public record UpdateCommand(
            String displayName,
            String description,
            String tags,
            boolean enabled) {
    }
}
