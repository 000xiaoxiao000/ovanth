package com.aiplatform.client;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Enables {@link AiPlatformProperties}. If the caller application does not scan this package,
 * 可在启动类加 {@code @Import(AiClientConfig.class)} 或扫描 com.aiplatform.client。
 */
@Configuration
@EnableConfigurationProperties(AiPlatformProperties.class)
public class AiClientConfig {
}
