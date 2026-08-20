package com.ovanth.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * ovanth 连接器 SDK。
 *
 * 业务线通过这个客户端拉取外部平台数据：
 *   - JIRA / 禅道 / TAPD 拉需求/用例/缺陷
 *   - Git 仓库拉源码
 *   - 覆盖率报告拉方法级覆盖率
 *
 * 调用 {@link OvanthDraftClient#requestBuilder()} 复用同一份 baseUrl / headers / 超时配置。
 *
 * 设计：所有凭证由 ovanth 控制台管, 业务线只传"同步范围"和"外部版本"，
 *     SDK 永远不传 token/email/apiUser/apiPassword 等敏感字段。
 */
@Component
public class OvanthConnectorClient {

    private final RestClient restClient;
    private final OvanthProperties properties;

    public OvanthConnectorClient(OvanthDraftClient draftClient, OvanthProperties properties) {
        this.restClient = draftClient.requestBuilder()
                .defaultHeader("X-Source", "oAT-service")
                .build();
        this.properties = properties;
    }

    /**
     * 业务线调用入口：拉取外部平台数据。
     *
     * @param connectorId      ovanth 控制台已配的连接器 id
     * @param rangeJson        同步范围 (JQL / paths / packageFilter 等), 可为 null
     * @param externalVersion  外部版本/分支/commit, 可为 null
     * @param limit            限制条数, 0 表示默认
     */
    public JsonNode invoke(String connectorId, JsonNode rangeJson, String externalVersion, int limit) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("connectorId", connectorId);
        if (rangeJson != null) {
            body.put("range", rangeJson);
        }
        if (externalVersion != null && !externalVersion.isBlank()) {
            body.put("externalVersion", externalVersion);
        }
        if (limit > 0) {
            body.put("limit", limit);
        }
        return restClient.post()
                .uri("/api/connectors/invoke")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
    }

    /** 控制台：列出当前租户全部连接器配置（不含 secret）。 */
    public JsonNode listConfigurations() {
        return restClient.get()
                .uri("/api/console/connectors")
                .header("X-Console-Token", properties.getToolToken() == null ? "" : properties.getToolToken())
                .retrieve()
                .body(JsonNode.class);
    }
}
