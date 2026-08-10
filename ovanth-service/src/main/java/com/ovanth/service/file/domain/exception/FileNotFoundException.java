package com.ovanth.service.file.domain.exception;

/**
 * 文件不存在或不属于当前租户（设计 §8.5 全局异常 → 404 FILE_NOT_FOUND）。
 */
public class FileNotFoundException extends RuntimeException {

    public FileNotFoundException(String message) {
        super(message);
    }
}
