package com.ovanth.service.assetimport.dto;

import com.ovanth.service.capability.domain.CapabilityKind;

/**
 * 导入条目（设计 §8.2 / §7.3）。selected=true 且 valid=true 才导入；valid=false 一律 rejected。
 */
public record ImportItem(
        boolean selected,
        String skillKey,
        String skillName,
        CapabilityKind skillType,
        String description,
        String instruction,
        String toolPolicy,
        String flowConfig,
        String version,
        boolean enabled) {
}
