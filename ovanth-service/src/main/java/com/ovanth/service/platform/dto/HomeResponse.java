package com.ovanth.service.platform.dto;

/**
 * 根路径信息响应（设计 §8.2：api 层统一返回 record）。
 */
public record HomeResponse(String name, String status, String frontendUrl, String apiBase) {
}
