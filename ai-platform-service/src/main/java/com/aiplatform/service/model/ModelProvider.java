package com.aiplatform.service.model;

public record ModelProvider(
        Long id,
        String tenantId,
        String name,
        String providerType,
        String baseUrl,
        String model,
        boolean apiKeyConfigured,
        boolean enabled,
        boolean defaultProvider,
        int maxTokens,
        double temperature,
        int timeoutSeconds) {
}
