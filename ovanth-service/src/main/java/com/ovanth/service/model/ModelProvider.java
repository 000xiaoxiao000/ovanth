package com.ovanth.service.model;

import java.time.Instant;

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
        int timeoutSeconds,
        Instant updatedAt) {
}
