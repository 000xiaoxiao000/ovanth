package com.ovanth.service.llm;

import com.ovanth.service.service.ModelProviderService;

public interface ModelClient {

    String generate(String systemPrompt, String userMessage);

    /**
     * 使用指定 provider 配置生成（业务线 × 模型路由）。
     * provider 为 null 时退化为默认解析（保持向后兼容）。实现类应覆盖本方法以支持 per-provider 调用。
     */
    default String generate(String systemPrompt, String userMessage, ModelProviderService.ResolvedProvider provider) {
        return generate(systemPrompt, userMessage);
    }
}
