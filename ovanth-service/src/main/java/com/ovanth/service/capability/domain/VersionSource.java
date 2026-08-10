package com.ovanth.service.capability.domain;

/**
 * 版本来源（设计 §4.2.2）。MANUAL 手工 / FILE_IMPORT 文件导入 / API 接口写入。
 */
public enum VersionSource {
    MANUAL,
    FILE_IMPORT,
    API
}
