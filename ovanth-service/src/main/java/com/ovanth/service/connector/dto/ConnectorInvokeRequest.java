package com.ovanth.service.connector.dto;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 连接器统一入参。
 *
 * 业务线只传"我会用哪些数据"——不传凭证。凭证在 ovanth 控制台配置。
 * 不同 connector 识别不同的 range 子键：
 *   JIRA/ZENTAO/TAPD: jql, projectKey, issueTypes, updatedSince
 *   GIT:               repoUrl (一次性), branch, paths (glob), commit (commitish)
 *   COVERAGE:          reportUrl (JaCoCo XML), packageFilter, classFilter
 */
public record ConnectorInvokeRequest(
        String connectorId,
        JsonNode range,
        String externalVersion,
        Integer limit) {
}
