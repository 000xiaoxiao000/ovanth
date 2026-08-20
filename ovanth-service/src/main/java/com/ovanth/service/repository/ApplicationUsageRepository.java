package com.ovanth.service.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Repository
@SuppressWarnings({"SqlResolve", "SqlNoDataSourceInspection"})
public class ApplicationUsageRepository {

    private static final String TABLE = "ovanth.ai_draft";
    private final JdbcTemplate jdbc;

    public ApplicationUsageRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 按租户聚合各业务线（application_id）的使用情况。
     * 阶段 1：调用量 / 成功数 / 失败数 / 最近活跃时间。
     * 阶段 2 升级为 GROUP BY application_id, model_provider_id 即得到「业务线 × 模型」矩阵。
     */
    public List<UsageRow> usageByTenant(String tenantId) {
        return jdbc.query(
                "SELECT application_id, COUNT(*) AS total, " +
                        "SUM(CASE WHEN status IN ('DONE','CONFIRMED') THEN 1 ELSE 0 END) AS success, " +
                        "SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END) AS failed, " +
                        "MAX(created_at) AS last_active " +
                        "FROM " + TABLE + " WHERE tenant_id = ? GROUP BY application_id " +
                        "ORDER BY last_active DESC NULLS LAST",
                usageRowMapper(), tenantId);
    }

    public record UsageRow(String applicationId, long total, long success, long failed,
                           OffsetDateTime lastActive) {
    }

    /**
     * 发现尚未注册到 application_registry 的业务线标识。
     * 来源：ai_draft 中已出现过的 application_id，排除已注册记录。
     */
    public List<UsageRow> discoverUnregistered(String tenantId, List<String> registeredIds) {
        if (registeredIds == null || registeredIds.isEmpty()) {
            return jdbc.query(
                    "SELECT application_id, COUNT(*) AS total, " +
                            "SUM(CASE WHEN status IN ('DONE','CONFIRMED') THEN 1 ELSE 0 END) AS success, " +
                            "SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END) AS failed, " +
                            "MAX(created_at) AS last_active " +
                            "FROM " + TABLE + " WHERE tenant_id = ? GROUP BY application_id " +
                            "ORDER BY last_active DESC NULLS LAST",
                    usageRowMapper(), tenantId);
        }
        String inClause = registeredIds.stream().map(s -> "?").collect(Collectors.joining(","));
        return jdbc.query(
                "SELECT application_id, COUNT(*) AS total, " +
                        "SUM(CASE WHEN status IN ('DONE','CONFIRMED') THEN 1 ELSE 0 END) AS success, " +
                        "SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END) AS failed, " +
                        "MAX(created_at) AS last_active " +
                        "FROM " + TABLE + " WHERE tenant_id = ? AND application_id NOT IN (" + inClause + ") " +
                        "GROUP BY application_id ORDER BY last_active DESC NULLS LAST",
                usageRowMapper(), tenantId, registeredIds.toArray());
    }

    private RowMapper<UsageRow> usageRowMapper() {
        return (rs, rowNum) -> new UsageRow(
                rs.getString("application_id"),
                rs.getLong("total"),
                rs.getLong("success"),
                rs.getLong("failed"),
                rs.getObject("last_active", OffsetDateTime.class));
    }
}
