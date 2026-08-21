package com.ovanth.service.llm;

import com.ovanth.service.service.ModelProviderService;

public interface ModelClient {

    String generate(String systemPrompt, String userMessage);

    /**
     * 生成并返回本次调用的 token 用量（若有）。
     * 仅当底层模型真实返回用量时 {@link GenerationResult#hasUsage()} 为 true；
     * 触发降级（无凭证 / 模型不可用）时文本由 {@code GracefulFallback} 生成，用量字段为 null。
     */
    GenerationResult generateWithUsage(String systemPrompt, String userMessage);

    /**
     * 使用指定 provider 配置生成（业务线 x 模型路由）。
     * provider 为 null 时退化为默认解析（保持向后兼容）。
     */
    default String generate(String systemPrompt, String userMessage, ModelProviderService.ResolvedProvider provider) {
        return generate(systemPrompt, userMessage);
    }

    default GenerationResult generateWithUsage(String systemPrompt, String userMessage,
                                               ModelProviderService.ResolvedProvider provider) {
        return new GenerationResult(generate(systemPrompt, userMessage, provider), null, null, null);
    }

    /**
     * 单次生成的文本与 token 用量。token 计数为 null 表示本次未产生真实用量（如降级响应）。
     */
    record GenerationResult(String text, String model, Long promptTokens, Long completionTokens) {
        public boolean hasUsage() {
            return promptTokens != null || completionTokens != null;
        }
    }
}
