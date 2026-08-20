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
 * 禅道适配器（开源版，私部署常见）。
 *
 * 配置 (configJson):
 *   {
 *     "baseUrl":   "https://zentao.example.com",
 *     "productId": 1            // 产品 id（可选, 范围覆盖）
 *   }
 * 凭证 (secretJson):
 *   { "username": "...", "password": "..." }
 *
 * range 输入:
 *   { "productId": 1, "limit": 200, "kind": "requirement|testcase|bug" }
 *
 * 走禅道 v1 (GET) 简化调用:  需求stories, 用例testcases, 缺陷bugs。
 * 注意：禅道 v1 用 zentao_token cookie, 实际生产请走登录拦截器。本适配器先做"最少能跑通"
 *       调用骨架, 真实环境通常配合配置拦截器 / 预登录共享 cookie。
 */
@Component
public class ZentaoConnectorAdapter implements ConnectorAdapter {

    private static final Map<String, String> KIND_TO_PATH = Map.of(
            "REQUIREMENT", "/api.php?m=story&f=all&status=active&product={productId}&limit={limit}",
            "TESTCASE",    "/api.php?m=testcase&f=getcases&product={productId}&limit={limit}",
            "DEFECT",      "/api.php?m=bug&f=all&product={productId}&limit={limit}",
            "ANY",         "/api.php?m=product&f=all"
    );

    private final RestTemplate http;
    private final ObjectMapper objectMapper;
    private final SecretProtector secretProtector;

    public ZentaoConnectorAdapter(@Qualifier("connectorRestTemplate") RestTemplate http,
                                  ObjectMapper objectMapper,
                                  SecretProtector secretProtector) {
        this.http = http;
        this.objectMapper = objectMapper;
        this.secretProtector = secretProtector;
    }

    @Override
    public String type() { return "ZENTAO"; }

    @Override
    public List<ConnectorDataItem> fetch(ConnectorConfig cfg, JsonNode range, String externalVersion, int limit)
            throws Exception {
        JsonNode cfgNode = objectMapper.readTree(cfg.getConfigJson());
        String baseUrl = textOr(cfgNode, "baseUrl", null);
        Integer productId = range != null && range.hasNonNull("productId")
                ? range.get("productId").asInt()
                : (cfgNode.hasNonNull("productId") ? cfgNode.get("productId").asInt() : null);
        if (baseUrl == null || baseUrl.isBlank()) {
            throw ConnectorException.configInvalid(cfg.getConnectorId(), "baseUrl");
        }
        if (productId == null) {
            throw ConnectorException.rangeInvalid(cfg.getConnectorId(), "productId required");
        }
        String secretJson = secretProtector.decrypt(cfg.getSecretJson());
        if (secretJson == null) throw ConnectorException.credentialsMissing(cfg.getConnectorId());
        JsonNode secretNode = objectMapper.readTree(secretJson);
        String username = textOr(secretNode, "username", null);
        String password = textOr(secretNode, "password", null);
        if (username == null || password == null) throw ConnectorException.credentialsMissing(cfg.getConnectorId());

        String kind = range != null && range.hasNonNull("kind")
                ? range.get("kind").asText().toUpperCase()
                : "REQUIREMENT";
        String pathTemplate = KIND_TO_PATH.getOrDefault(kind, KIND_TO_PATH.get("REQUIREMENT"));
        URI uri = UriComponentsBuilder.fromHttpUrl(baseUrl)
                .path(pathTemplate)
                .build(productId, Math.min(limit, 200));

        HttpHeaders headers = new HttpHeaders();
        // 禅道鉴权通常走 zentao_token cookie, 此处用 Basic 兜底对接需要 BasicAuth 的私部署。
        headers.setBasicAuth(username, password);
        headers.add(HttpHeaders.ACCEPT, "application/json");

        JsonNode body;
        try {
            ResponseEntity<JsonNode> resp = http.exchange(uri, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
            if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
                throw ConnectorException.upstreamFailure(cfg.getConnectorId(), resp.getStatusCode().value(), "empty");
            }
            body = resp.getBody();
        } catch (HttpStatusCodeException hce) {
            throw ConnectorException.upstreamFailure(cfg.getConnectorId(), hce.getStatusCode().value(), hce.getResponseBodyAsString());
        }

        List<ConnectorDataItem> out = new ArrayList<>();
        JsonNode arr = body.isArray() ? body : body.get("data");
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
        if (externalId == null) externalId = textOr(n, "title", null);
        if (externalId == null) return null;
        String title = textOr(n, "title", null);
        if (title == null) title = textOr(n, "name", externalId);
        StringBuilder content = new StringBuilder();
        if (n.hasNonNull("spec"))     content.append(n.get("spec").asText()).append('\n');
        if (n.hasNonNull("steps"))    content.append(n.get("steps").asText()).append('\n');
        if (n.hasNonNull("desc"))     content.append(n.get("desc").asText());
        String kindNorm = kind.equals("TESTCASE") ? "TESTCASE"
                : kind.equals("DEFECT") ? "DEFECT" : "REQUIREMENT";
        String raw;
        try {
            raw = objectMapper.writeValueAsString(n);
        } catch (Exception e) {
            raw = "{}";
        }
        return new ConnectorDataItem(kindNorm, externalId, title, content.toString().trim(),
                null, null, raw);
    }

    private String textOr(JsonNode n, String key, String def) {
        if (n == null || !n.hasNonNull(key)) return def;
        return n.get(key).asText();
    }
}
