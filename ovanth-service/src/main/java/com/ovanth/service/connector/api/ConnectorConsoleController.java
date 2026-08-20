package com.ovanth.service.connector.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.ovanth.service.connector.domain.ConnectorType;
import com.ovanth.service.connector.dto.ConnectorSummary;
import com.ovanth.service.connector.repository.ConnectorInvocationRepository;
import com.ovanth.service.connector.service.ConnectorConfigService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 控制台管理连接器（设计 §8.4：所有 /api/console/** 已自动过 ConsoleTokenInterceptor）。
 * 主要动作:
 *   GET    /api/console/connectors                  -> 列表
 *   POST   /api/console/connectors                  -> 新建/更新 (upsert)
 *   PUT    /api/console/connectors/{id}             -> 局部更新 (可选传 secret, 留空=不变)
 *   DELETE /api/console/connectors/{id}             -> 删除
 *   GET    /api/console/connectors/invocations/{id} -> 调用审计（前 50 条）
 */
@RestController
@RequestMapping("/api/console/connectors")
public class ConnectorConsoleController {

    private final ConnectorConfigService configService;
    private final ConnectorInvocationRepository invocationRepo;

    public ConnectorConsoleController(ConnectorConfigService configService,
                                      ConnectorInvocationRepository invocationRepo) {
        this.configService = configService;
        this.invocationRepo = invocationRepo;
    }

    @GetMapping
    public List<ConnectorSummary> list() {
        return configService.listAll();
    }

    @GetMapping("/{connectorId}")
    public ConnectorSummary get(@PathVariable String connectorId) {
        return configService.get(connectorId);
    }

    @PostMapping
    public Map<String, Object> upsert(@RequestBody UpsertRequest body) {
        ConnectorType type = body.type() == null ? ConnectorType.JIRA : ConnectorType.parse(body.type());
        configService.upsert(body.connectorId(), type, body.displayName(),
                body.config(), body.secret(), body.enabled(), body.description());
        return Map.of("ok", true, "connectorId", body.connectorId());
    }

    @PutMapping("/{connectorId}")
    public Map<String, Object> update(@PathVariable String connectorId,
                                      @RequestBody UpsertRequest body) {
        ConnectorType type = body.type() == null ? null : ConnectorType.parse(body.type());
        configService.update(connectorId, type, body.displayName(),
                body.config(), body.secret(), body.enabled(), body.description());
        return Map.of("ok", true, "connectorId", connectorId);
    }

    @DeleteMapping("/{connectorId}")
    public Map<String, Object> delete(@PathVariable String connectorId) {
        int n = configService.delete(connectorId);
        return Map.of("ok", true, "deleted", n);
    }

    @GetMapping("/{connectorId}/invocations")
    public List<?> listInvocations(@PathVariable String connectorId) {
        return invocationRepo.listByConnector(connectorId, 50);
    }

    public record UpsertRequest(
            String connectorId,
            String type,
            String displayName,
            JsonNode config,
            JsonNode secret,
            Boolean enabled,
            String description) {
    }
}
