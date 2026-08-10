package com.ovanth.service.llm;

public interface ModelClient {

    String generate(String systemPrompt, String userMessage);
}
