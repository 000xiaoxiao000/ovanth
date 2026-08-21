package com.ovanth.service.repository;

import com.ovanth.service.config.PlatformProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Token 用量计量（设计 §业务线接入 / Token 监控）。
 * 每次成功的模型生成都会落一条记录，按业务线聚合后可展示「消耗 / 估算成本 / 排行」。
 */
@Repository
@SuppressWarnings({"SqlResolve", "SqlNoDataSourceInspection"})
public class TokenUsageRepository {

    private static final String TABLE = "ovanth.token_usage";
    private final JdbcTemplate jdbc;
    private final PlatformProperties properties;

    public TokenUsageRepository(JdbcTemplate jdbc, PlatformProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    public void save(String tenantId, String applicationId, String model,
                     long promptTokens, long completionTokens) {
        long costCent = costCent(model, promptTokens, completionTokens);
        jdbc.update("INSERT INTO " + TABLE +
                        " (tenant_id, application_id, model, prompt_tokens, completion_tokens, cost_cent, created_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                tenantId, applicationId, model, promptTokens, completionTokens, costCent);
    }

    /** 按业务线聚合 token 消耗与成本，便于控制台列表/详情直接合并。 */
    public Map<String, TokenTotal> totalsByTenant(String tenantId) {
        return jdbc.query(
                "SELECT application_id, SUM(prompt_tokens) AS p, SUM(completion_tokens) AS c, " +
                        "SUM(cost_cent) AS cost FROM " + TABLE + " WHERE tenant_id = ? GROUP BY application_id",
                tokenTotalMapper(), tenantId).stream()
                .collect(Collectors.toMap(TokenTotal::applicationId, Function.identity()));
    }

    /** 自指定时间起、某业务线累计消耗的 token 数（prompt + completion），用于配额限流。 */
    public long tokensSince(String tenantId, String applicationId, java.sql.Timestamp since) {
        Long v = jdbc.queryForObject("SELECT COALESCE(SUM(prompt_tokens + completion_tokens), 0) FROM " + TABLE
                        + " WHERE tenant_id = ? AND application_id = ? AND created_at >= ?",
                Long.class, tenantId, applicationId, since);
        return v != null ? v : 0L;
    }

    public record TokenTotal(String applicationId, long promptTokens, long completionTokens, long costCent) {
    }

    private long costCent(String model, long promptTokens, long completionTokens) {
        PlatformProperties.ModelPrice price = properties.getTokenPricing().get(model);
        if (price == null) {
            return 0L;
        }
        long inputCost = (long) (promptTokens * price.inputCentPer1k() / 1000.0);
        long outputCost = (long) (completionTokens * price.outputCentPer1k() / 1000.0);
        return inputCost + outputCost;
    }

    private RowMapper<TokenTotal> tokenTotalMapper() {
        return (rs, rowNum) -> new TokenTotal(
                rs.getString("application_id"),
                rs.getLong("p"),
                rs.getLong("c"),
                rs.getLong("cost"));
    }
}
