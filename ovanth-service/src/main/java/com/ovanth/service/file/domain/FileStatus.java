package com.ovanth.service.file.domain;

/**
 * 文件生命周期状态（设计 §4.2.4 / §9.2）：
 * {@code PENDING} 两阶段落库的中间态（不可见）；{@code ACTIVE} 正常可用；{@code DELETED} 已删除。
 */
public enum FileStatus {
    PENDING,
    ACTIVE,
    DELETED
}
