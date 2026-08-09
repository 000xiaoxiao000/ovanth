package com.aiplatform.service.llm;

public interface ModelClient {

    String generate(String systemPrompt, String userMessage);
}
