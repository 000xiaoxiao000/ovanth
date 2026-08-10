package com.ovanth.service.platform.web;

/**
 * 统一错误响应体（设计 §8.5 / §13）：
 * {@code { "error": "SNAKE_UPPER_CODE", "message": "...", "path": "..." }}
 */
public record ApiError(String error, String message, String path) {
}
