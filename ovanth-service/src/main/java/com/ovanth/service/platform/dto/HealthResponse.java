package com.ovanth.service.platform.dto;

/**
 * 健康检查响应（设计 §8.1）。
 */
public record HealthResponse(String status, boolean apiKeyConfigured, boolean consoleTokenEnabled) {
}
