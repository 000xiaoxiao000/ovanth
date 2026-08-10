package com.ovanth.service.capability.domain;

/**
 * 版本状态（设计 §4.2.2 / §7.1）。DRAFT 草稿 / PUBLISHED 已发布 / ARCHIVED 已归档。
 * 版本内容准不可变：PUBLISHED 后禁止修改 instruction/tool_policy/flow_config。
 */
public enum VersionStatus {
    DRAFT,
    PUBLISHED,
    ARCHIVED
}
