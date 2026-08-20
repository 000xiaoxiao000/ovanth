package com.ovanth.service.connector.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ovanth.service.connector.adapter.ConnectorAdapter;
import com.ovanth.service.connector.domain.ConnectorConfig;
import com.ovanth.service.connector.domain.ConnectorException;
import com.ovanth.service.connector.domain.ConnectorInvocation;
import com.ovanth.service.connector.dto.ConnectorDataItem;
import com.ovanth.service.connector.dto.ConnectorInvokeRequest;
import com.ovanth.service.connector.dto.ConnectorInvokeResponse;
import com.ovanth.service.connector.repository.ConnectorConfigRepository;
import com.ovanth.service.connector.repository.ConnectorInvocationRepository;
import com.ovanth.service.security.SecretProtector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * 业务线 invoke 入口。按 connectorId 加载配置, 调 registry 路由到 adapter, 写调用历史。
 * 凭证缺失/范围无效/上游失败任一情况: 抛 {@link ConnectorException} 或返回 success=false 出参, 不允许返回空列表假装成功。
 */
@Service
public class ConnectorInvocationService {

    private static final Logger log = LoggerFactory.getLogger(ConnectorInvocationService.class);
    private static final int DEFAULT_LIMIT = 200;

    private final ConnectorConfigRepository configRepo;
    private final ConnectorInvocationRepository invocationRepo;
    private final ConnectorRegistry registry;
    private final SecretProtector secretProtector;
    private final ObjectMapper objectMapper;

    public ConnectorInvocationService(ConnectorConfigRepository configRepo,
                                      ConnectorInvocationRepository invocationRepo,
                                      ConnectorRegistry registry,
                                      SecretProtector secretProtector,
                                      ObjectMapper objectMapper) {
        this.configRepo = configRepo;
        this.invocationRepo = invocationRepo;
        this.registry = registry;
        this.secretProtector = secretProtector;
        this.objectMapper = objectMapper;
    }

    /**
     * 按入参执行一次 invoke。返回总是 {@link ConnectorInvokeResponse}, 即使失败也带 success=false。
     * 内部异常落 invocation.error 后再包成出参返回 — 不让业务线端面对 500。
     */
    @Transactional
    public ConnectorInvokeResponse invoke(ConnectorInvokeRequest req, String source) {
        if (req == null || req.connectorId() == null || req.connectorId().isBlank()) {
            throw ConnectorException.rangeInvalid("(none)", "connectorId is required");
        }
        ConnectorConfig cfg = configRepo.findById(req.connectorId())
                .orElseThrow(() -> new ConnectorException("OVANTH-CONNECTOR-NOT-FOUND",
                        "connector config not found: " + req.connectorId()));

        if (!cfg.isEnabled()) {
            throw new ConnectorException("OVANTH-CONNECTOR-DISABLED",
                    "connector is disabled: " + cfg.getConnectorId());
        }

        ConnectorAdapter adapter = registry.get(cfg.getConnectorType().name())
                .orElseThrow(() -> new ConnectorException("OVANTH-CONNECTOR-UNSUPPORTED",
                        "adapter not registered for type: " + cfg.getConnectorType()));

        String invocationId = UUID.randomUUID().toString();
        ConnectorInvocation invocation = new ConnectorInvocation();
        invocation.setConnectorId(cfg.getConnectorId());
        invocation.setInvocationId(invocationId);
        invocation.setRangeJson(req.range() == null ? null : req.range().toString());
        invocation.setExternalVersion(req.externalVersion());
        invocation.setSource(source);
        invocationRepo.create(invocation);

        JsonNode range = req.range();
        int limit = req.limit() == null || req.limit() <= 0 ? DEFAULT_LIMIT : Math.min(req.limit(), 1000);

        try {
            // 把解密后的敏感字段塞到 config.secretJson 之外的内存对象, 避免 adapter 自己再做解密；
            // 这里直接复用 cfg（secretJson 字段已被读取后保持原样, 由 adapter 主动通过 secretProtector 解密）
            List<ConnectorDataItem> data = adapter.fetch(cfg, range, req.externalVersion(), limit);
            invocationRepo.finish(invocationId, "SUCCESS", data == null ? 0 : data.size(), null);
            return ConnectorInvokeResponse.ok(cfg.getConnectorId(), cfg.getConnectorType().name(),
                    invocationId, data == null ? List.of() : data);
        } catch (ConnectorException ce) {
            invocationRepo.finish(invocationId, "FAILED", 0, ce.getCode() + ": " + ce.getMessage());
            log.warn("connector {} invoke failed: {}", cfg.getConnectorId(), ce.getMessage());
            return ConnectorInvokeResponse.fail(cfg.getConnectorId(), cfg.getConnectorType().name(),
                    invocationId, ce.getCode(), ce.getMessage());
        } catch (Exception ex) {
            String code = "OVANTH-CONNECTOR-UNEXPECTED";
            invocationRepo.finish(invocationId, "FAILED", 0, code + ": " + ex.getMessage());
            log.error("connector {} invoke unexpected error", cfg.getConnectorId(), ex);
            return ConnectorInvokeResponse.fail(cfg.getConnectorId(), cfg.getConnectorType().name(),
                    invocationId, code, ex.getMessage());
        }
    }

    /** 仅给 SDK 用, 获取 SecProtector 给 SDK 单元测试调。 */
    public SecretProtector getSecretProtector() { return secretProtector; }

    public ObjectMapper getObjectMapper() { return objectMapper; }
}
