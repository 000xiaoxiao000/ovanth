package com.ovanth.service.connector.dto;

import java.util.List;

/**
 * 连接器 invoke 出参。
 *
 * - success=true: dataList 非空（可能 0 条, e.g. 范围太大没命中）
 * - success=false: error.code 描述失败原因（凭证缺失/范围无效/上游失败）
 */
public record ConnectorInvokeResponse(
        String connectorId,
        String connectorType,
        String invocationId,
        boolean success,
        int itemCount,
        List<ConnectorDataItem> dataList,
        ConnectorError error) {

    public static ConnectorInvokeResponse ok(String connectorId, String connectorType, String invocationId,
                                             List<ConnectorDataItem> data) {
        return new ConnectorInvokeResponse(connectorId, connectorType, invocationId, true,
                data == null ? 0 : data.size(), data, null);
    }

    public static ConnectorInvokeResponse fail(String connectorId, String connectorType, String invocationId,
                                               String code, String message) {
        return new ConnectorInvokeResponse(connectorId, connectorType, invocationId, false, 0, null,
                new ConnectorError(code, message));
    }

    public record ConnectorError(String code, String message) {}
}
