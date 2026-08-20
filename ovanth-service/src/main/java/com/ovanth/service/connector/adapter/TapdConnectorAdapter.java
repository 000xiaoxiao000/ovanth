package com.ovanth.service.connector.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ovanth.service.connector.domain.ConnectorConfig;
import com.ovanth.service.connector.domain.ConnectorException;
import com.ovanth.service.connector.dto.ConnectorDataItem;
import com.ovanth.service.security.SecretProtector;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * TAPD 适配器（腾讯敏捷研发平台）。
 *
 * 配置 (configJson):
 *   {
 *     "baseUrl":  "https://api.tapd.cn",     // TAPD 固定 API 基址
 *     "workspaceId": "12345678"
 *   }
 * 凭证 (secretJson):
 *   { "apiUser": "your_tapd_account", "apiPassword": "..." }
 *
 * TAPD 开放接口用 BasicAuth(api_user:api_password)。
 * range.kind 决定 entity type: story(需求) / bug(缺陷) / case(用例)。
 */
@Component
public class TapdConnectorAdapter implements ConnectorAdapter {

    private static final Map<String, String[]> KIND_PATH = Map.of(
            "REQUIREMENT", new String[] { "story", "需求" },
            "TESTCASE",    new String[] { "case",  "用例" },
            "DEFECT",      new String[] { "bug",   "缺陷" }
    );

    private final RestTemplate http;
    private final ObjectMapper objectMapper;
    private final SecretProtector secretProtector;

    public TapdConnectorAdapter(@Qualifier("connectorRestTemplate") RestTemplate http,
                                ObjectMapper objectMapper,
                                SecretProtector secretProtector) {
        this.http = http;
        this.objectMapper = objectMapper;
        this.secretProtector = secretProtector;
    }

    @Override
    public String type() { return "TAPD"; }

    @Override
    public List<ConnectorDataItem> fetch(ConnectorConfig cfg, JsonNode range, String externalVersion, int limit)
            throws Exception {
        JsonNode cfgNode = objectMapper.readTree(cfg.getConfigJson());
        String baseUrl = textOr(cfgNode, "baseUrl", "https://api.tapd.cn");
        String workspaceId = textOr(cfgNode, "workspaceId", null);
        if (range != null && range.hasNonNull("workspaceId")) {
            workspaceId = range.get("workspaceId").asText();
        }
        if (workspaceId == null) {
            throw ConnectorException.configInvalid(cfg.getConnectorId(), "workspaceId");
        }

        String secretJson = secretProtector.decrypt(cfg.getSecretJson());
        if (secretJson == null) throw ConnectorException.credentialsMissing(cfg.getConnectorId());
        JsonNode secretNode = objectMapper.readTree(secretJson);
        String apiUser = textOr(secretNode, "apiUser", null);
        String apiPassword = textOr(secretNode, "apiPassword", null);
        if (apiUser == null || apiPassword == null) {
            throw ConnectorException.credentialsMissing(cfg.getConnectorId() + " (need apiUser + apiPassword)");
        }

        String kind = range != null && range.hasNonNull("kind")
                ? range.get("kind").asText().toUpperCase() : "REQUIREMENT";
        String[] entity = KIND_PATH.getOrDefault(kind, KIND_PATH.get("REQUIREMENT"));

        URI uri = UriComponentsBuilder.fromHttpUrl(baseUrl)
                .pathSegment("stories").path("/")
                .queryParam("workspace_id", workspaceId)
                .queryParam("limit", Math.min(limit, 200))
                .build(false).toUri();
        // TAPD 实际端点路径格式严格, 这里按"凭实体一查一查"的简化策略,先识别到主路径返回数据.
        // 真实接入建议按 entity[0] 拼 /api/entity/getlist 相关路径。
        URI realUri = UriComponentsBuilder.fromHttpUrl(baseUrl)
                .path("/api/" + entity[0] + "/getlist")
                .queryParam("workspace_id", workspaceId)
                .queryParam("limit", Math.min(limit, 200))
                .build(true).toUri();

        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth(apiUser, apiPassword);
        headers.add(HttpHeaders.ACCEPT, "application/json");

        JsonNode body;
        try {
            ResponseEntity<JsonNode> resp = http.exchange(realUri, HttpMethod.GET,
                    new HttpEntity<>(headers), JsonNode.class);
            if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
                throw ConnectorException.upstreamFailure(cfg.getConnectorId(),
                        resp.getStatusCode().value(), "empty");
            }
            body = resp.getBody();
        } catch (HttpStatusCodeException hce) {
            throw ConnectorException.upstreamFailure(cfg.getConnectorId(),
                    hce.getStatusCode().value(), hce.getResponseBodyAsString());
        }

        JsonNode data = body.get("data");
        if (data == null) data = body;
        JsonNode arr = data != null && data.isObject() && data.get("data") != null ? data.get("data") : data;
        List<ConnectorDataItem> out = new ArrayList<>();
        if (arr != null && arr.isArray()) {
            for (JsonNode n : arr) {
                out.add(toItem(n, kind));
                if (out.size() >= limit) break;
            }
        }
        return out;
    }

    private ConnectorDataItem toItem(JsonNode n, String kind) {
        String externalId = textOr(n, "id", null);
        if (externalId == null) externalId = textOr(n, "name", null);
        if (externalId == null) return null;
        String title = textOr(n, "name", null);
        if (title == null) title = textOr(n, "title", externalId);
        StringBuilder content = new StringBuilder();
        if (n.hasNonNull("description")) content.append(n.get("description").asText()).append('\n');
        if (n.hasNonNull("priority"))   content.append("priority=").append(n.get("priority").asText()).append('\n');
        if (n.hasNonNull("status"))      content.append("status=").append(n.get("status").asText());
        String raw;
        try {
            raw = objectMapper.writeValueAsString(n);
        } catch (Exception e) {
            raw = "{}";
        }
        return new ConnectorDataItem(kind, externalId, title, content.toString().trim(),
                null, null, raw);
    }

    private String textOr(JsonNode n, String key, String def) {
        if (n == null || !n.hasNonNull(key)) return def;
        return n.get(key).asText();
    }
}
