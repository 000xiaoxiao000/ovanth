package com.ovanth.service.connector.domain;

import com.ovanth.service.platform.domain.PlatformException;

/**
 * 连接器相关错误。区分业务错误（凭证不对、URL 不可达、范围参数缺失）和系统错误。
 * 业务错误直接返回前端；系统错误落 500 并写入 invocation 的 error 字段。
 */
public class ConnectorException extends PlatformException {

    public ConnectorException(String code, String message) {
        super(code, message);
    }

    public ConnectorException(String code, String message, Throwable cause) {
        super(code, message, cause);
    }

    /** 凭证缺失或不可读。 */
    public static ConnectorException credentialsMissing(String connectorId) {
        return new ConnectorException("OVANTH-CONNECTOR-CRED-MISSING",
                "connector '" + connectorId + "' credentials are not configured in ovanth console");
    }

    /** 配置项不合法（如缺 URL、缺 projectKey）。 */
    public static ConnectorException configInvalid(String connectorId, String field) {
        return new ConnectorException("OVANTH-CONNECTOR-CFG-INVALID",
                "connector '" + connectorId + "' config invalid, missing field: " + field);
    }

    /** 调用外部平台失败（HTTP 401/403/404/5xx）。 */
    public static ConnectorException upstreamFailure(String connectorId, int status, String body) {
        String snip = body == null ? "" : (body.length() > 200 ? body.substring(0, 200) + "..." : body);
        return new ConnectorException("OVANTH-CONNECTOR-UPSTREAM",
                "connector '" + connectorId + "' upstream failure " + status + ": " + snip);
    }

    /** 范围参数不合法（同步范围为空等）。 */
    public static ConnectorException rangeInvalid(String connectorId, String reason) {
        return new ConnectorException("OVANTH-CONNECTOR-RANGE-INVALID",
                "connector '" + connectorId + "' range invalid: " + reason);
    }
}
