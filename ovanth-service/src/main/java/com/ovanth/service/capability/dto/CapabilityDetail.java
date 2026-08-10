package com.ovanth.service.capability.dto;

/**
 * 能力详情（设计 §8.2）：Summary + 当前版本 + 全部版本（含大字段）。
 */
public record CapabilityDetail(
        CapabilitySummary summary,
        CapabilityVersionSummary currentVersion,
        java.util.List<CapabilityVersionSummary> versions) {
}
