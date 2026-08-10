package com.ovanth.service.assetimport.dto;

import java.util.List;

/**
 * 导入请求（设计 §8.2）。
 */
public record ImportRequest(List<ImportItem> items) {
}
