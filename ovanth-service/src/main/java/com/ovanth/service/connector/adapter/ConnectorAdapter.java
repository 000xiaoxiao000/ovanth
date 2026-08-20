package com.ovanth.service.connector.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.ovanth.service.connector.domain.ConnectorConfig;
import com.ovanth.service.connector.dto.ConnectorDataItem;

import java.util.List;

/**
 * 连接器适配器接口。
 *
 * 一次 invoke 生命周期:
 *   1. 校验解析后的 configJson / secretJson 非空
 *   2. 解析 range (JsonNode), 校验业务必填
 *   3. 调外部平台拉数据
 *   4. 标准成 {@link ConnectorDataItem} 列表返回
 *
 * 实现不应 mock 数据。凭证缺失 / URL 不可达 / 范围非法 一律抛 {@link com.ovanth.service.connector.domain.ConnectorException},
 * 不返回 mock 列表。
 */
public interface ConnectorAdapter {

    /**
     * 类型标识。Spring 容器内只暴露一个实例, type 用于注册表索引。
     */
    String type();

    /**
     * 真实拉取。range 来自业务线入参; config/secret 来自 ovanth 控制台配置。
     * 实现不需要自己解析 JSON, 已在上层解好。
     */
    List<ConnectorDataItem> fetch(ConnectorConfig config, JsonNode range, String externalVersion, int limit)
            throws Exception;

    /**
     * 业务线按下 connector 类型禁用同一个 connector 的同名时方便校验。
     * 实际校验在服务层完成, 这里只是一个能力声明。
     */
    default boolean requiresCredentials() { return true; }
}
