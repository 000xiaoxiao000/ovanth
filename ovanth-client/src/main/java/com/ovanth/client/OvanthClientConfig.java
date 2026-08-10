package com.ovanth.client;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Enables {@link OvanthProperties}. If the caller application does not scan this package,
 * 可在启动类加 {@code @Import(OvanthClientConfig.class)} 或扫描 com.ovanth.client。
 */
@Configuration
@EnableConfigurationProperties(OvanthProperties.class)
public class OvanthClientConfig {
}
