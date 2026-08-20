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
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * JIRA 适配器。
 *
 * 配置 (非敏感 configJson):
 *   {
 *     "baseUrl":  "https://your-tenant.atlassian.net",   // JIRA Cloud 基础 URL
 *     "projectKey": "WEB3"                                 // 默认项目 key, 可被 range.projectKey 覆盖
 *   }
 * 凭证 (加密 secretJson):
 *   { "email": "...", "apiToken": "..." }  // Atlassian API Token
 *
 * range 输入:
 *   {
 *     "jql": "project = WEB3 AND issuetype in (Story, Bug) ORDER BY created DESC",
 *     "issueTypes": ["REQUIREMENT","TESTCASE","DEFECT"],
 *     "updatedSince": "2026-01-01T00:00:00Z"
 *   }
 *
 * 映射规则:
 *   Story/Epic/Task -> REQUIREMENT
 *   TestCase/Test    -> TESTCASE
 *   Bug/Defect      -> DEFECT
 */
@Component
public class JiraConnectorAdapter implements ConnectorAdapter {

    private static final Map<String, String> ISSUE_TYPE_TO_KIND = Map.of(
            "story", "REQUIREMENT",
            "epic", "REQUIREMENT",
            "task", "REQUIREMENT",
            "improvement", "REQUIREMENT",
            "new feature", "REQUIREMENT",
            "test", "TESTCASE",
            "test case", "TESTCASE",
            "bug", "DEFECT",
            "defect", "DEFECT"
    );

    private final RestTemplate http;
    private final ObjectMapper objectMapper;
    private final SecretProtector secretProtector;

    public JiraConnectorAdapter(@Qualifier("connectorRestTemplate") RestTemplate http,
                                ObjectMapper objectMapper,
                                SecretProtector secretProtector) {
        this.http = http;
        this.objectMapper = objectMapper;
        this.secretProtector = secretProtector;
    }

    @Override
    public String type() { return "JIRA"; }

    @Override
    public List<ConnectorDataItem> fetch(ConnectorConfig cfg, JsonNode range, String externalVersion, int limit)
            throws Exception {
        if (cfg.getConfigJson() == null || cfg.getConfigJson().isBlank()) {
            throw ConnectorException.configInvalid(cfg.getConnectorId(), "configJson");
        }
        JsonNode cfgNode = objectMapper.readTree(cfg.getConfigJson());
        String baseUrl = textOr(cfgNode, "baseUrl", null);
        String projectKey = textOr(cfgNode, "projectKey", null);
        if (baseUrl == null || baseUrl.isBlank()) {
            throw ConnectorException.configInvalid(cfg.getConnectorId(), "baseUrl");
        }
        if (range != null && range.hasNonNull("projectKey")) {
            projectKey = range.get("projectKey").asText();
        }
        if (projectKey == null || projectKey.isBlank()) {
            throw ConnectorException.rangeInvalid(cfg.getConnectorId(), "projectKey required (configJson or range)");
        }

        String secretJson = secretProtector.decrypt(cfg.getSecretJson());
        if (secretJson == null || secretJson.isBlank()) {
            throw ConnectorException.credentialsMissing(cfg.getConnectorId());
        }
        JsonNode secretNode = objectMapper.readTree(secretJson);
        String email = textOr(secretNode, "email", null);
        String apiToken = textOr(secretNode, "apiToken", null);
        if (email == null || apiToken == null) {
            throw ConnectorException.credentialsMissing(cfg.getConnectorId() + " (need email + apiToken)");
        }

        String jql = range == null || range.get("jql") == null
                ? "project = " + projectKey + " ORDER BY created DESC"
                : range.get("jql").asText();
        if (range != null && range.hasNonNull("updatedSince")) {
            jql = jql + " AND updated >= \"" + range.get("updatedSince").asText() + "\"";
        }

        URI searchUri = UriComponentsBuilder.fromHttpUrl(baseUrl)
                .path("/rest/api/3/search")
                .queryParam("jql", jql)
                .queryParam("maxResults", Math.min(limit, 100))
                .queryParam("fields", "summary,description,issuetype,priority,status,updated,version")
                .build(true).toUri();

        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.AUTHORIZATION,
                "Basic " + Base64.getEncoder()
                        .encodeToString((email + ":" + apiToken).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        headers.add(HttpHeaders.ACCEPT, "application/json");

        JsonNode body;
        try {
            ResponseEntity<JsonNode> resp = http.exchange(searchUri, HttpMethod.GET,
                    new HttpEntity<>(headers), JsonNode.class);
            if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
                throw ConnectorException.upstreamFailure(cfg.getConnectorId(),
                        resp.getStatusCode().value(), "empty body");
            }
            body = resp.getBody();
        } catch (HttpStatusCodeException hce) {
            throw ConnectorException.upstreamFailure(cfg.getConnectorId(),
                    hce.getStatusCode().value(),
                    hce.getResponseBodyAsString());
        }

        List<ConnectorDataItem> out = new ArrayList<>();
        JsonNode issues = body.get("issues");
        if (issues != null && issues.isArray()) {
            for (JsonNode issue : issues) {
                ConnectorDataItem item = toItem(issue, cfg.getConnectorId(), baseUrl);
                if (item != null) out.add(item);
                if (out.size() >= limit) break;
            }
        }
        return out;
    }

    private ConnectorDataItem toItem(JsonNode issue, String connectorId, String baseUrl) {
        String key = textOr(issue, "key", null);
        String id = textOr(issue, "id", null);
        if (key == null) return null;
        JsonNode fields = issue.get("fields");
        if (fields == null) return null;
        String summary = textOr(fields, "summary", "(no summary)");
        String issueTypeName = fields.hasNonNull("issuetype")
                ? textOr(fields.get("issuetype"), "name", "")
                : "";
        String kind = ISSUE_TYPE_TO_KIND.getOrDefault(issueTypeName.trim().toLowerCase(), "REQUIREMENT");
        String content = descriptionText(fields.get("description"));
        String url = baseUrl + "/browse/" + key;

        String raw;
        try {
            raw = objectMapper.writeValueAsString(issue);
        } catch (Exception e) {
            raw = "{}";
        }
        return new ConnectorDataItem(kind, key, summary, content, null, url, raw);
    }

    private String descriptionText(JsonNode desc) {
        if (desc == null || desc.isNull()) return "";
        // ADF (Atlassian Doc Format) 退化取顶层 paragraph.text
        if (desc.isObject() && desc.has("content") && desc.get("content").isArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonNode block : desc.get("content")) {
                if (block.has("content") && block.get("content").isArray()) {
                    for (JsonNode inner : block.get("content")) {
                        if (inner.has("text")) sb.append(inner.get("text").asText());
                    }
                }
                sb.append('\n');
            }
            return sb.toString().trim();
        }
        return desc.asText("");
    }

    private String textOr(JsonNode n, String key, String def) {
        if (n == null || !n.hasNonNull(key)) return def;
        return n.get(key).asText();
    }
}
