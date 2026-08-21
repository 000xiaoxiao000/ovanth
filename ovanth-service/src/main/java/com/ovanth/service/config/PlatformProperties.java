package com.ovanth.service.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

@ConfigurationProperties(prefix = "platform")
public class PlatformProperties {

    private String consoleToken;
    private String encryptionKey;
    private String frontendUrl;
    private String corsOrigins = "http://localhost:5173";
    private String fileStorageDir = "./data/files";

    /**
     * 各模型的 token 计价（每 1K tokens 的人民币分）。用于估算业务线接入的算力成本。
     * 未配置的模型按 0 成本计入；key 与模型名（ResolvedProvider.model()）一致即可命中。
     * 例：platform.token-pricing.gpt-4o.input-cent-per-1k: 30
     */
    private Map<String, ModelPrice> tokenPricing = Map.of();

    public synchronized String getConsoleToken() {
        return consoleToken;
    }

    public void setConsoleToken(String consoleToken) {
        this.consoleToken = consoleToken;
    }

    public String getEncryptionKey() {
        return encryptionKey;
    }

    public void setEncryptionKey(String encryptionKey) {
        this.encryptionKey = encryptionKey;
    }

    public String getFrontendUrl() {
        return frontendUrl;
    }

    public void setFrontendUrl(String frontendUrl) {
        this.frontendUrl = frontendUrl;
    }

    public String getCorsOrigins() {
        return corsOrigins;
    }

    public void setCorsOrigins(String corsOrigins) {
        this.corsOrigins = corsOrigins;
    }

    public String getFileStorageDir() {
        return fileStorageDir;
    }

    public void setFileStorageDir(String fileStorageDir) {
        this.fileStorageDir = fileStorageDir;
    }

    public Map<String, ModelPrice> getTokenPricing() {
        return tokenPricing;
    }

    public void setTokenPricing(Map<String, ModelPrice> tokenPricing) {
        this.tokenPricing = tokenPricing;
    }

    /** 单模型 token 单价（每 1K tokens 的人民币分）。 */
    public record ModelPrice(long inputCentPer1k, long outputCentPer1k) {
    }
}
