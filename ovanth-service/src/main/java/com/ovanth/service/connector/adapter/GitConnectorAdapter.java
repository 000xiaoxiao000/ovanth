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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Git 仓库适配器（GitHub / GitLab 兼容）。
 *
 * 配置 (configJson):
 *   {
 *     "provider":   "GITHUB",          // GITHUB / GITLAB（决定 API 路径）
 *     "repoUrl":    "git@github.com:owner/repo.git",  // 仅做诊断展示, 实际用 API
 *     "apiBase":    "https://api.github.com",
 *     "defaultBranch": "main"
 *   }
 * 凭证 (secretJson):
 *   { "token": "ghp_xxx..." }       // GitHub PAT / GitLab personal access token
 *
 * range 输入:
 *   {
 *     "branch":    "main",
 *     "paths":     ["src/main/java/com/example"],
 *     "extensions":[".java"],
 *     "maxBytes": 1048576
 *   }
 *
 * 用 GitHub/GitLab 各自的"获取仓库树 + 拉 raw 文件"接口,
 * 不做 git clone（适配器层 stateless, 不落本地仓）。
 */
@Component
public class GitConnectorAdapter implements ConnectorAdapter {

    private final RestTemplate http;
    private final ObjectMapper objectMapper;
    private final SecretProtector secretProtector;

    public GitConnectorAdapter(@Qualifier("connectorRestTemplate") RestTemplate http,
                               ObjectMapper objectMapper,
                               SecretProtector secretProtector) {
        this.http = http;
        this.objectMapper = objectMapper;
        this.secretProtector = secretProtector;
    }

    @Override
    public String type() { return "GIT"; }

    @Override
    public List<ConnectorDataItem> fetch(ConnectorConfig cfg, JsonNode range, String externalVersion, int limit)
            throws Exception {
        JsonNode cfgNode = objectMapper.readTree(cfg.getConfigJson());
        String provider = textOr(cfgNode, "provider", "GITHUB");
        String apiBase = textOr(cfgNode, "apiBase", provider.equals("GITLAB") ? "https://gitlab.com/api/v4" : "https://api.github.com");
        String repoSpec = extractRepo(textOr(cfgNode, "repoUrl", null));
        if (repoSpec == null || !repoSpec.contains("/")) {
            throw ConnectorException.configInvalid(cfg.getConnectorId(), "repoUrl (owner/repo)");
        }

        String secretJson = secretProtector.decrypt(cfg.getSecretJson());
        if (secretJson == null) throw ConnectorException.credentialsMissing(cfg.getConnectorId());
        JsonNode secretNode = objectMapper.readTree(secretJson);
        String token = textOr(secretNode, "token", null);
        String username = textOr(secretNode, "username", null);
        String password = textOr(secretNode, "password", null);

        // 凭证：优先 token（PAT）；否则走用户名+密码（Basic Auth，GitLab 自建常用）。
        String authHeader;
        if (token != null) {
            authHeader = tokenHeader(provider, token);
        } else if (username != null && password != null) {
            String basic = Base64.getEncoder().encodeToString(
                (username + ":" + password).getBytes(StandardCharsets.UTF_8));
            authHeader = "Basic " + basic;
        } else {
            throw ConnectorException.credentialsMissing(
                cfg.getConnectorId() + " (need token or username+password)");
        }

        String branch = textOr(range, "branch", textOr(cfgNode, "defaultBranch", "main"));
        Integer maxBytes = range != null && range.hasNonNull("maxBytes") ? range.get("maxBytes").asInt(1024 * 1024) : 1024 * 1024;

        // 1. 拉 tree
        URI treeUri = provider.equals("GITLAB")
                ? UriComponentsBuilder.fromHttpUrl(apiBase)
                    .pathSegment("projects", encode(repoSpec), "repository", "tree")
                    .queryParam("ref", branch).queryParam("recursive", true).queryParam("per_page", limit).build(true).toUri()
                : UriComponentsBuilder.fromHttpUrl(apiBase)
                    .pathSegment("repos", repoSpec, "git", "trees", branch)
                    .queryParam("recursive", 1).build(true).toUri();

        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.AUTHORIZATION, authHeader);
        headers.add(HttpHeaders.ACCEPT, "application/json");

        JsonNode treeBody;
        try {
            ResponseEntity<JsonNode> resp = http.exchange(treeUri, HttpMethod.GET,
                    new HttpEntity<>(headers), JsonNode.class);
            if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
                throw ConnectorException.upstreamFailure(cfg.getConnectorId(), resp.getStatusCode().value(), "tree empty");
            }
            treeBody = resp.getBody();
        } catch (HttpStatusCodeException hce) {
            throw ConnectorException.upstreamFailure(cfg.getConnectorId(), hce.getStatusCode().value(), hce.getResponseBodyAsString());
        }

        JsonNode treeArr = treeBody.get("tree");
        if (treeArr == null || !treeArr.isArray()) {
            throw ConnectorException.upstreamFailure(cfg.getConnectorId(), 500, "no tree field");
        }

        String commitSha = externalVersion != null ? externalVersion
                : (treeBody.has("sha") ? treeBody.get("sha").asText() : branch);

        List<ConnectorDataItem> out = new ArrayList<>();
        int idx = 0;
        for (JsonNode node : treeArr) {
            if (out.size() >= limit) break;
            if (!"blob".equals(textOr(node, "type", ""))) continue;
            String path = textOr(node, "path", null);
            if (path == null) continue;
            if (!matchesPaths(range, path)) continue;
            if (!matchesExtensions(range, path)) continue;
            long size = node.hasNonNull("size") ? node.get("size").asLong(0) : 0;
            if (size > maxBytes) continue;
            String content = fetchBlob(provider, apiBase, repoSpec, path, branch, headers);
            if (content == null) continue;
            String url = provider.equals("GITLAB")
                    ? "https://gitlab.com/" + repoSpec + "/-/raw/" + branch + "/" + path
                    : "https://github.com/" + repoSpec + "/blob/" + branch + "/" + path;
            String raw;
            try {
                raw = objectMapper.writeValueAsString(node);
            } catch (Exception e) {
                raw = "{}";
            }
            out.add(new ConnectorDataItem("SOURCE", commitSha + ":" + path, path, content,
                    commitSha, url, raw));
            idx++;
        }
        return out;
    }

    private String fetchBlob(String provider, String apiBase, String repoSpec, String path,
                             String branch, HttpHeaders headers) {
        try {
            URI uri = provider.equals("GITLAB")
                    ? UriComponentsBuilder.fromHttpUrl(apiBase)
                        .pathSegment("projects", encode(repoSpec), "repository", "files", encode(path))
                        .queryParam("ref", branch).build(true).toUri()
                    : UriComponentsBuilder.fromHttpUrl(apiBase)
                        .pathSegment("repos", repoSpec, "contents", path)
                        .queryParam("ref", branch).build(true).toUri();
            ResponseEntity<JsonNode> resp = http.exchange(uri, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
            if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) return null;
            JsonNode body = resp.getBody();
            if (body.hasNonNull("content")) {
                String b64 = body.get("content").asText().replaceAll("\\s", "");
                return new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8);
            }
            return null;
        } catch (Exception ex) {
            return null;
        }
    }

    private String extractRepo(String url) {
        if (url == null) return null;
        String s = url.trim();
        if (s.endsWith(".git")) s = s.substring(0, s.length() - 4);
        int colonAt = s.indexOf(':');
        if (colonAt > 0) s = s.substring(colonAt + 1);     // git@host:owner/repo
        int slashAt = s.indexOf('/');
        if (slashAt < 0) return s;
        String tail = s.substring(slashAt + 1);
        // 移除 host
        int secondSlash = tail.indexOf('/');
        return secondSlash >= 0 ? tail.substring(secondSlash + 1) : tail;
    }

    private String tokenHeader(String provider, String token) {
        return provider.equals("GITLAB") ? "Bearer " + token : "token " + token;
    }

    private boolean matchesPaths(JsonNode range, String path) {
        if (range == null || !range.has("paths") || !range.get("paths").isArray()) return true;
        for (JsonNode p : range.get("paths")) {
            String prefix = p.asText();
            if (path.startsWith(prefix)) return true;
        }
        return false;
    }

    private boolean matchesExtensions(JsonNode range, String path) {
        if (range == null || !range.has("extensions") || !range.get("extensions").isArray()) return true;
        for (JsonNode e : range.get("extensions")) {
            String ext = e.asText();
            if (path.endsWith(ext)) return true;
        }
        return false;
    }

    private String encode(String s) {
        return java.net.URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private String textOr(JsonNode n, String key, String def) {
        if (n == null || !n.hasNonNull(key)) return def;
        return n.get(key).asText();
    }
}
