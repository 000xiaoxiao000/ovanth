package com.ovanth.service.assetimport.dto;

import java.util.List;

/**
 * 导入预览响应（设计 §8.2 / §10.2）。无效项标红（valid=false + reason）。
 */
public record ImportPreviewResponse(
        String fileId,
        String fileName,
        List<ImportPreviewItem> items) {
}
