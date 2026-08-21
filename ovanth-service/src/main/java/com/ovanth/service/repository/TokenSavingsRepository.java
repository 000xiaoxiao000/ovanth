package com.ovanth.service.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 省 token 杠杆的 ROI 计量（设计 §11.4 / 四杠杆）。
 *
 * <p>每次杠杆生效时落一条 {@code ovanth.token_savings}：省下的 prompt/completion token 与折算成本（分）。
 * 杠杆类型：CACHE_HIT（结果/语义缓存命中）、MODEL_ROUTING（路由到更廉价模型）、CONTEXT_TRIM（上下文裁剪）。
 * 控制台可据此按杠杆聚合，量化“省了多少 token / 多少钱”。</p>
 */
@Repository
@SuppressWarnings({"SqlResolve", "SqlNoDataSourceInspection"})
public class TokenSavingsRepository {

    private static final String TABLE = "ovanth.token_savings";
    private final JdbcTemplate jdbc;

    public TokenSavingsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void save(String tenantId, String applicationId, String lever, String model,
                     long savedPromptTokens, long savedCompletionTokens, long savedCostCent) {
        jdbc.update("INSERT INTO " + TABLE + " "
                        + "(tenant_id, application_id, lever, model, saved_prompt_tokens, saved_completion_tokens, saved_cost_cent, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                tenantId, applicationId, lever, model, savedPromptTokens, savedCompletionTokens, savedCostCent);
    }

    /** 按杠杆聚合（租户级，用于控制台 ROI 总览）。 */
    public List<SavingTotal> totalsByTenant(String tenantId) {
        return jdbc.query("SELECT lever, SUM(saved_prompt_tokens) p, SUM(saved_completion_tokens) c, "
                        + "SUM(saved_cost_cent) cost, COUNT(*) cnt FROM " + TABLE + " WHERE tenant_id = ? GROUP BY lever",
                savingTotalMapper(null), tenantId);
    }

    /** 按业务线聚合（租户级，用于列表/详情展示每个业务线的省 token 战果）。 */
    public Map<String, SavingTotal> mapByTenant(String tenantId) {
        return jdbc.query("SELECT application_id, SUM(saved_prompt_tokens) p, SUM(saved_completion_tokens) c, "
                        + "SUM(saved_cost_cent) cost, COUNT(*) cnt FROM " + TABLE + " WHERE tenant_id = ? GROUP BY application_id",
                savingTotalMapper("application_id"), tenantId).stream()
                .collect(Collectors.toMap(SavingTotal::applicationId, Function.identity()));
    }

    public record SavingTotal(String applicationId, String lever, long savedPromptTokens,
                              long savedCompletionTokens, long savedCostCent, long count) {
    }

    private RowMapper<SavingTotal> savingTotalMapper(String appCol) {
        return (rs, rowNum) -> new SavingTotal(
                appCol != null ? rs.getString(appCol) : null,
                appCol != null ? null : rs.getString("lever"),
                rs.getLong("p"),
                rs.getLong("c"),
                rs.getLong("cost"),
                rs.getLong("cnt"));
    }
}
