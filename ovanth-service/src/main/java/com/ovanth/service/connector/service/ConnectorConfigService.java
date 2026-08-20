package com.ovanth.service.connector.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ovanth.service.connector.domain.ConnectorConfig;
import com.ovanth.service.connector.domain.ConnectorType;
import com.ovanth.service.connector.dto.ConnectorSummary;
import com.ovanth.service.connector.repository.ConnectorConfigRepository;
import com.ovanth.service.security.SecretProtector;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 控制台 CRUD：新建 / 更新 / 删除 / 列表。凭证通过 SecretProtector 加密存。
 */
@Service
public class ConnectorConfigService {

    private final ConnectorConfigRepository repo;
    private final SecretProtector secretProtector;
    private final ObjectMapper objectMapper;

    public ConnectorConfigService(ConnectorConfigRepository repo,
                                  SecretProtector secretProtector,
                                  ObjectMapper objectMapper) {
        this.repo = repo;
        this.secretProtector = secretProtector;
        this.objectMapper = objectMapper;
    }

    public void upsert(String connectorId, ConnectorType type, String displayName,
                       JsonNode configNode, JsonNode secretNode, Boolean enabled, String description) {
        ConnectorConfig cfg = new ConnectorConfig();
        cfg.setConnectorId(connectorId);
        cfg.setConnectorType(type == null ? ConnectorType.JIRA : type);
        cfg.setDisplayName(displayName == null ? connectorId : displayName);
        cfg.setConfigJson(toJson(configNode));
        cfg.setSecretJson(toJson(secretProtector.encrypt(toJson(secretNode))));
        cfg.setEnabled(enabled == null ? true : enabled);
        cfg.setDescription(description);
        repo.upsert(cfg);
    }

    public void update(String connectorId, ConnectorType type, String displayName,
                       JsonNode configNode, JsonNode secretNode, Boolean enabled, String description) {
        String secretJson = null;
        if (secretNode != null && !secretNode.isNull()) {
            secretJson = toJson(secretProtector.encrypt(toJson(secretNode)));
        }
        repo.update(connectorId, type, displayName,
                configNode == null ? null : toJson(configNode),
                secretJson, enabled, description);
    }

    public List<ConnectorSummary> listAll() {
        return repo.listAll().stream().map(this::toSummary).toList();
    }

    public ConnectorSummary get(String connectorId) {
        return repo.findById(connectorId).map(this::toSummary)
                .orElseThrow(() -> new IllegalArgumentException("connector not found: " + connectorId));
    }

    public int delete(String connectorId) {
        return repo.delete(connectorId);
    }

    private ConnectorSummary toSummary(ConnectorConfig cfg) {
        // 不回传 secretJson, 仅告知"是否已配置"
        boolean hasSecret = cfg.getSecretJson() != null && !cfg.getSecretJson().isBlank();
        return new ConnectorSummary(
                cfg.getConnectorId(),
                cfg.getConnectorType().name(),
                cfg.getDisplayName(),
                cfg.isEnabled(),
                cfg.getDescription(),
                cfg.getConfigJson(),
                hasSecret,
                cfg.getUpdatedAt() == null ? null : cfg.getUpdatedAt().toString());
    }

    private String toJson(Object o) {
        if (o == null) return null;
        try {
            return objectMapper.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("invalid json payload", e);
        }
    }
}
