package com.ovanth.service.connector.domain;

/**
 * 内置连接器类型（外部数据源适配）。
 * 故意写成 enum 而非任意字符串, 业务线前端下拉和后端校验都强制收敛。
 */
public enum ConnectorType {
    JIRA,
    ZENTAO,
    TAPD,
    GIT,
    COVERAGE;

    public static ConnectorType parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("connector type is required");
        }
        try {
            return ConnectorType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("unsupported connector type: " + raw);
        }
    }
}
