package com.ovanth.service.platform.web;

import com.ovanth.service.capability.domain.exception.CapabilityDisabledException;
import com.ovanth.service.capability.domain.exception.CapabilityNotExecutableException;
import com.ovanth.service.capability.domain.exception.CapabilityNotFoundException;
import com.ovanth.service.capability.domain.exception.CapabilityNotPublishedException;
import com.ovanth.service.capability.domain.exception.VersionNotFoundException;
import com.ovanth.service.file.domain.exception.FileNotFoundException;
import com.ovanth.service.service.QuotaExceededException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * 全局异常处理（设计 §8.5）：统一错误响应 {@code {error, message, path}}。
 * 顺带修掉「IllegalArgumentException 直接冒泡成 500」的旧问题。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(CapabilityNotFoundException.class)
    public ResponseEntity<ApiError> capabilityNotFound(CapabilityNotFoundException e, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "CAPABILITY_NOT_FOUND", e.getMessage(), request);
    }

    @ExceptionHandler(VersionNotFoundException.class)
    public ResponseEntity<ApiError> versionNotFound(VersionNotFoundException e, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "VERSION_NOT_FOUND", e.getMessage(), request);
    }

    @ExceptionHandler(FileNotFoundException.class)
    public ResponseEntity<ApiError> fileNotFound(FileNotFoundException e, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "FILE_NOT_FOUND", e.getMessage(), request);
    }

    @ExceptionHandler(CapabilityDisabledException.class)
    public ResponseEntity<ApiError> capabilityDisabled(CapabilityDisabledException e, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "CAPABILITY_DISABLED_CONFLICT", e.getMessage(), request);
    }

    @ExceptionHandler(CapabilityNotPublishedException.class)
    public ResponseEntity<ApiError> capabilityNotPublished(CapabilityNotPublishedException e, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "CAPABILITY_NOT_PUBLISHED_CONFLICT", e.getMessage(), request);
    }

    @ExceptionHandler(CapabilityNotExecutableException.class)
    public ResponseEntity<ApiError> capabilityNotExecutable(CapabilityNotExecutableException e, HttpServletRequest request) {
        return build(HttpStatus.UNPROCESSABLE_ENTITY, "CAPABILITY_NOT_EXECUTABLE", e.getMessage(), request);
    }

    @ExceptionHandler({IllegalArgumentException.class, HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class,
            MaxUploadSizeExceededException.class})
    public ResponseEntity<ApiError> badRequest(Exception e, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "BAD_REQUEST", e.getMessage(), request);
    }

    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<ApiError> forbidden(SecurityException e, HttpServletRequest request) {
        return build(HttpStatus.FORBIDDEN, "FORBIDDEN", e.getMessage(), request);
    }

    @ExceptionHandler(QuotaExceededException.class)
    public ResponseEntity<ApiError> quotaExceeded(QuotaExceededException e, HttpServletRequest request) {
        return build(HttpStatus.TOO_MANY_REQUESTS, "QUOTA_EXCEEDED", e.getMessage(), request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> internalError(Exception e, HttpServletRequest request) {
        log.error("unhandled error on {}: {}", request.getRequestURI(), e.toString(), e);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "internal server error", request);
    }

    private ResponseEntity<ApiError> build(HttpStatus status, String code, String message, HttpServletRequest request) {
        return ResponseEntity.status(status)
                .body(new ApiError(code, message == null ? status.getReasonPhrase() : message, request.getRequestURI()));
    }
}
