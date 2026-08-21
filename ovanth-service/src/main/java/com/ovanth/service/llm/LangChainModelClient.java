package com.ovanth.service.llm;

import com.ovanth.service.service.ModelProviderService;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;
import dev.langchain4j.model.openai.OpenAiChatModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;

@Component
public class LangChainModelClient implements ModelClient {

    private static final Logger log = LoggerFactory.getLogger(LangChainModelClient.class);
    private static final int MAX_ATTEMPTS = 2;

    private final ModelProviderService providers;
    private final GracefulFallback fallback;

    public LangChainModelClient(ModelProviderService providers, GracefulFallback fallback) {
        this.providers = providers;
        this.fallback = fallback;
    }

    @Override
    public String generate(String systemPrompt, String userMessage) {
        return generateWithUsage(systemPrompt, userMessage).text();
    }

    @Override
    public String generate(String systemPrompt, String userMessage, ModelProviderService.ResolvedProvider provider) {
        return generateWithUsage(systemPrompt, userMessage, provider).text();
    }

    @Override
    public GenerationResult generateWithUsage(String systemPrompt, String userMessage) {
        return generateWithUsage(systemPrompt, userMessage, null);
    }

    @Override
    public GenerationResult generateWithUsage(String systemPrompt, String userMessage,
                                              ModelProviderService.ResolvedProvider provider) {
        ModelProviderService.ResolvedProvider p = provider != null ? provider : providers.resolve();
        if (!StringUtils.hasText(p.apiKey())) {
            return new GenerationResult(
                    fallback.unavailable("chat", "no model provider credential is configured"),
                    p.model(), null, null);
        }

        RuntimeException lastFailure = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                ChatResponse response = chatModel(p).chat(SystemMessage.from(systemPrompt), UserMessage.from(userMessage));
                if (response != null && response.aiMessage() != null && StringUtils.hasText(response.aiMessage().text())) {
                    TokenUsage usage = response.tokenUsage();
                    Long prompt = usage != null && usage.inputTokenCount() != null
                            ? usage.inputTokenCount().longValue() : null;
                    Long completion = usage != null && usage.outputTokenCount() != null
                            ? usage.outputTokenCount().longValue() : null;
                    return new GenerationResult(response.aiMessage().text(), p.model(), prompt, completion);
                }
                log.warn("AI model returned empty response, attempt={}", attempt);
            } catch (RuntimeException e) {
                lastFailure = e;
                log.warn("AI model call failed, attempt={}/{}: {}", attempt, MAX_ATTEMPTS, e.toString());
            }
        }

        return new GenerationResult(
                fallback.unavailable("model.generate", lastFailure == null ? "empty response" : lastFailure.getMessage()),
                p.model(), null, null);
    }

    private ChatModel chatModel(ModelProviderService.ResolvedProvider provider) {
        return OpenAiChatModel.builder()
                .baseUrl(provider.baseUrl())
                .apiKey(provider.apiKey())
                .modelName(provider.model())
                .maxTokens(provider.maxTokens())
                .temperature(provider.temperature())
                .timeout(Duration.ofSeconds(provider.timeoutSeconds()))
                .responseFormat("json_object")
                .parallelToolCalls(false)
                .build();
    }
}
