package com.ovanth.service.assetimport.dto;

import com.ovanth.service.capability.domain.CapabilityKind;

/**
 * 导入预览条目（设计 §8.2 / §7.3）。valid=false 时前端禁用勾选；
 * 强行提交也会被导入编排拒绝（status=rejected）。
 */
public record ImportPreviewItem(
        int index,
        String skillKey,
        String skillName,
        CapabilityKind skillType,
        String description,
        String instruction,
        String toolPolicy,
        String flowConfig,
        String version,
        boolean enabled,
        boolean valid,
        String reason,
        boolean suggestedSelected) {
}
