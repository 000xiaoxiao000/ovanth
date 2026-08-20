package com.ovanth.service.platform.domain;

/**
 * 跨域业务异常统一基类。
 * 子类携带具体 code + message,由 GlobalExceptionHandler 映射成统一 JSON 错误响应。
 * 注意：capability / file 模块各自有直继承 RuntimeException 的小异常（设计 §8.5）,
 * 后续统一收口时改继承本类。
 */
public class PlatformException extends RuntimeException {

    private final String code;

    public PlatformException(String code, String message) {
        super(message);
        this.code = code;
    }

    public PlatformException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
