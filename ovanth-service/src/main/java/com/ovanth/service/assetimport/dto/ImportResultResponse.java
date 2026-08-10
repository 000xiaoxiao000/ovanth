package com.ovanth.service.assetimport.dto;

import java.util.List;

/**
 * 导入结果（设计 §10.2）。整体事务：任一失败全部回滚；
 * 无效项返回 status=rejected 与原因（修复 P4）。
 */
public record ImportResultResponse(
        String fileId,
        int imported,
        List<ImportResultItem> items) {

    public record ImportResultItem(
            String skillKey,
            String skillName,
            String version,
            String status,
            String reason) {
    }
}
