package com.aiplatform.service.repository;

import com.aiplatform.service.model.AiDraft;
import com.aiplatform.service.model.AiDraftStatus;
import com.aiplatform.service.model.AiTaskRequest;
import com.aiplatform.service.security.RequestScope;
import com.aiplatform.service.security.RequestScopeFilter;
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
public class AiDraftRepository {

    private static final String TABLE = "ai_platform.ai_draft";

    private final JdbcTemplate jdbc;

    public AiDraftRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void create(String taskId, AiTaskRequest request, String contextJson, RequestScope scope) {
        jdbc.update("INSERT INTO " + TABLE + " (task_id, biz, application_id, tenant_id, user_id, intent, session_id, skill_key, skill_version, status, context, ai_generated) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE)",
                taskId, request.getApplicationId(), request.getApplicationId(), scope.tenantId(), scope.userId(),
                request.getIntent(), request.getSessionId(), request.getSkillKey(), request.getSkillVersion(),
                AiDraftStatus.PENDING.name(), contextJson);
    }

    public Optional<AiDraft> findByTaskId(String taskId) {
        RequestScope scope = RequestScopeFilter.current();
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? AND task_id = ?",
                        rowMapper(), scope.tenantId(), taskId)
                .stream()
                .findFirst();
    }

    public List<AiDraft> findBySessionId(String sessionId, int limit) {
        RequestScope scope = RequestScopeFilter.current();
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? AND session_id = ? ORDER BY created_at DESC LIMIT ?",
                rowMapper(), scope.tenantId(), sessionId, limit);
    }

    public List<AiDraft> listRecent(int limit) {
        RequestScope scope = RequestScopeFilter.current();
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? ORDER BY created_at DESC LIMIT ?",
                rowMapper(), scope.tenantId(), limit);
    }

    public List<AiDraft> findByStatus(String status, int limit) {
        RequestScope scope = RequestScopeFilter.current();
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? AND status = ? ORDER BY created_at DESC LIMIT ?",
                rowMapper(), scope.tenantId(), status, limit);
    }

    public void markRunning(String taskId) {
        jdbc.update("UPDATE " + TABLE + " SET status = ?, updated_at = CURRENT_TIMESTAMP WHERE tenant_id = ? AND task_id = ?",
                AiDraftStatus.RUNNING.name(), RequestScopeFilter.current().tenantId(), taskId);
    }

    public void markDone(String taskId, String payloadJson) {
        jdbc.update("UPDATE " + TABLE + " SET status = ?, payload = ?, error = NULL, updated_at = CURRENT_TIMESTAMP WHERE tenant_id = ? AND task_id = ?",
                AiDraftStatus.DONE.name(), payloadJson, RequestScopeFilter.current().tenantId(), taskId);
    }

    public void markFailed(String taskId, String error) {
        jdbc.update("UPDATE " + TABLE + " SET status = ?, error = ?, updated_at = CURRENT_TIMESTAMP WHERE tenant_id = ? AND task_id = ?",
                AiDraftStatus.FAILED.name(), error, RequestScopeFilter.current().tenantId(), taskId);
    }

    public void confirm(String taskId, boolean confirmed) {
        AiDraftStatus status = confirmed ? AiDraftStatus.CONFIRMED : AiDraftStatus.REJECTED;
        jdbc.update("UPDATE " + TABLE + " SET status = ?, confirmed_at = CASE WHEN ? THEN CURRENT_TIMESTAMP ELSE confirmed_at END, updated_at = CURRENT_TIMESTAMP WHERE tenant_id = ? AND task_id = ?",
                status.name(), confirmed, RequestScopeFilter.current().tenantId(), taskId);
    }

    private RowMapper<AiDraft> rowMapper() {
        return (rs, rowNum) -> mapRow(rs);
    }

    private AiDraft mapRow(ResultSet rs) throws SQLException {
        AiDraft draft = new AiDraft();
        draft.setId(rs.getLong("id"));
        draft.setTaskId(rs.getString("task_id"));
        draft.setApplicationId(rs.getString("application_id"));
        draft.setTenantId(rs.getString("tenant_id"));
        draft.setUserId(rs.getString("user_id"));
        draft.setIntent(rs.getString("intent"));
        draft.setSessionId(rs.getString("session_id"));
        draft.setSkillKey(rs.getString("skill_key"));
        draft.setSkillVersion(rs.getString("skill_version"));
        draft.setStatus(AiDraftStatus.valueOf(rs.getString("status")));
        draft.setContext(rs.getString("context"));
        draft.setPayload(rs.getString("payload"));
        draft.setError(rs.getString("error"));
        draft.setAiGenerated(rs.getBoolean("ai_generated"));
        draft.setCreatedAt(getOffsetDateTime(rs, "created_at"));
        draft.setUpdatedAt(getOffsetDateTime(rs, "updated_at"));
        draft.setConfirmedAt(getOffsetDateTime(rs, "confirmed_at"));
        return draft;
    }

    private OffsetDateTime getOffsetDateTime(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class);
    }
}
