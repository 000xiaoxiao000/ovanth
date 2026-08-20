package com.ovanth.service.connector.dto;

/**
 * 标准化数据条目:拉到的所有"需求/用例/缺陷/文件/覆盖率方法"都映射成这一行,
 * 让 oAT 写回 verification 库时不必关心来源系统。
 *
 * kind 决定语义, oAT 端按 kind 落到对应 verification asset 类型 (REQUIREMENT / TESTCASE / DEFECT / SOURCE / COVERAGE)。
 */
public record ConnectorDataItem(
        String kind,           // REQUIREMENT / TESTCASE / DEFECT / SOURCE / COVERAGE_METHOD
        String externalId,     // 来源平台原始 id (JIRA-1234, Git sha, etc.)
        String title,
        String content,        // 主要内容 (描述 / 用例步骤 / 文件内容片段 / 方法签名)
        String externalVersion,// 来源平台版本号 / 分支 / commit
        String url,            // 来源平台原始链接
        String rawJson         // 原始 JSON（oAT 想看完整结构就拿这个）
) {
}
