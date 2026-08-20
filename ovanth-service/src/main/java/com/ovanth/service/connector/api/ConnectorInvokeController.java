package com.ovanth.service.connector.api;

import com.ovanth.service.connector.dto.ConnectorInvokeRequest;
import com.ovanth.service.connector.dto.ConnectorInvokeResponse;
import com.ovanth.service.connector.service.ConnectorInvocationService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 业务线 (oAT-service) 调用入口。不走 ConsoleTokenInterceptor（业务线不能持有 console token）,
 * 仅依赖 TenantContextFilter 提供的租户隔离。
 *
 * 入口:
 *   POST /api/connectors/invoke
 *     header: X-Tenant-Id, X-User-Id
 *     body:   { connectorId, range:{...}, externalVersion, limit }
 *
 * 注意：Range 永远不包含凭证, 凭证只存在 ovanth 控制台。Token 一律不出 ovanth 边界。
 */
@RestController
@RequestMapping("/api/connectors")
public class ConnectorInvokeController {

    private final ConnectorInvocationService invocationService;

    public ConnectorInvokeController(ConnectorInvocationService invocationService) {
        this.invocationService = invocationService;
    }

    @PostMapping("/invoke")
    public ConnectorInvokeResponse invoke(@RequestBody ConnectorInvokeRequest req,
                                          @RequestHeader(value = "X-Source", required = false) String source) {
        return invocationService.invoke(req, source == null ? "external" : source);
    }
}
