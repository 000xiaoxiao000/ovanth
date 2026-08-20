package com.ovanth.service.connector.config;

import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

/**
 * 连接器统一 HTTP 客户端：read timeout 30s, connect 10s。
 * 不重试（让 adapter 自己决定是否要针对 5xx 重试）。
 */
@Configuration
public class ConnectorHttpClientConfig {

    @Bean(name = "connectorRestTemplate")
    public RestTemplate connectorRestTemplate(RestTemplateBuilder builder) {
        return builder
                .setConnectTimeout(Duration.ofSeconds(10))
                .setReadTimeout(Duration.ofSeconds(30))
                .build();
    }
}
