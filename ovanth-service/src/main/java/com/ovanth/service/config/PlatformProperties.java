package com.ovanth.service.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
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

    /**
     * 未注册 / 未鉴权业务线的准入策略。
     * STRICT：未注册即拦截（默认，向后兼容历史行为）；
     * SANDBOX：放行但强制廉价模型 + 小配额（限模型+quota）；
     * PERMISSIVE：放行，使用默认模型与默认配额，仅做计量不做限制。
     */
    private AccessMode accessMode = AccessMode.STRICT;

    /** 模型分级路由：按意图 / 关键词 / 请求显式档位把任务路由到不同模型档位。 */
    private ModelRouterConfig modelRouter = new ModelRouterConfig();

    /** 结果 / 语义缓存：相同（或语义相似）prompt 命中缓存直接返回，零 token。 */
    private ResponseCacheConfig responseCache = new ResponseCacheConfig();

    /** 上下文裁剪：只传必要长度，超长系统提示 / 用户消息截断，控制单次请求 token 预算。 */
    private ContextTrimConfig contextTrim = new ContextTrimConfig();

    /** 配额限流：按业务线每日 token 配额拦截超额调用，防止单业务线打爆共享算力。 */
    private QuotaConfig quota = new QuotaConfig();

    public enum AccessMode { STRICT, SANDBOX, PERMISSIVE }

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

    public AccessMode getAccessMode() {
        return accessMode;
    }

    public void setAccessMode(AccessMode accessMode) {
        this.accessMode = accessMode;
    }

    public ModelRouterConfig getModelRouter() {
        return modelRouter;
    }

    public void setModelRouter(ModelRouterConfig modelRouter) {
        this.modelRouter = modelRouter;
    }

    public ResponseCacheConfig getResponseCache() {
        return responseCache;
    }

    public void setResponseCache(ResponseCacheConfig responseCache) {
        this.responseCache = responseCache;
    }

    public ContextTrimConfig getContextTrim() {
        return contextTrim;
    }

    public void setContextTrim(ContextTrimConfig contextTrim) {
        this.contextTrim = contextTrim;
    }

    public QuotaConfig getQuota() {
        return quota;
    }

    public void setQuota(QuotaConfig quota) {
        this.quota = quota;
    }

    /** 单模型 token 单价（每 1K tokens 的人民币分，支持小数，便于精确估算 DeepSeek 真实单价）。 */
    public record ModelPrice(double inputCentPer1k, double outputCentPer1k) {
    }

    /** 模型分级路由配置。 */
    public static class ModelRouterConfig {
        private boolean enabled = true;
        private String defaultTier = "standard";
        private String sandboxTier = "cheap";
        /** 档位名 -> 该档位使用的模型名（复用默认 provider 的凭证/baseUrl，仅替换 model）。 */
        private Map<String, TierModel> tiers = Map.of();
        /** 意图 -> 档位（如 chat -> cheap，复杂 skill 走 premium）。 */
        private Map<String, String> intentTiers = Map.of();
        /** 命中即升档到 premium 的关键词（在用户消息中匹配）。 */
        private List<String> premiumKeywords = List.of();

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getDefaultTier() {
            return defaultTier;
        }

        public void setDefaultTier(String defaultTier) {
            this.defaultTier = defaultTier;
        }

        public String getSandboxTier() {
            return sandboxTier;
        }

        public void setSandboxTier(String sandboxTier) {
            this.sandboxTier = sandboxTier;
        }

        public Map<String, TierModel> getTiers() {
            return tiers;
        }

        public void setTiers(Map<String, TierModel> tiers) {
            this.tiers = tiers;
        }

        public Map<String, String> getIntentTiers() {
            return intentTiers;
        }

        public void setIntentTiers(Map<String, String> intentTiers) {
            this.intentTiers = intentTiers;
        }

        public List<String> getPremiumKeywords() {
            return premiumKeywords;
        }

        public void setPremiumKeywords(List<String> premiumKeywords) {
            this.premiumKeywords = premiumKeywords;
        }
    }

    /** 单档位模型配置。 */
    public static class TierModel {
        private String model;

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }
    }

    /** 结果 / 语义缓存配置。 */
    public static class ResponseCacheConfig {
        private boolean enabled = true;
        private long ttlSeconds = 3600;
        private int maxEntries = 2000;
        private boolean semanticEnabled = false;
        private double semanticThreshold = 0.92;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public long getTtlSeconds() {
            return ttlSeconds;
        }

        public void setTtlSeconds(long ttlSeconds) {
            this.ttlSeconds = ttlSeconds;
        }

        public int getMaxEntries() {
            return maxEntries;
        }

        public void setMaxEntries(int maxEntries) {
            this.maxEntries = maxEntries;
        }

        public boolean isSemanticEnabled() {
            return semanticEnabled;
        }

        public void setSemanticEnabled(boolean semanticEnabled) {
            this.semanticEnabled = semanticEnabled;
        }

        public double getSemanticThreshold() {
            return semanticThreshold;
        }

        public void setSemanticThreshold(double semanticThreshold) {
            this.semanticThreshold = semanticThreshold;
        }
    }

    /** 上下文裁剪配置。 */
    public static class ContextTrimConfig {
        private boolean enabled = true;
        private int maxUserChars = 12000;
        private int maxSystemChars = 4000;
        private int maxTokensPerRequest = 16000;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public int getMaxUserChars() {
            return maxUserChars;
        }

        public void setMaxUserChars(int maxUserChars) {
            this.maxUserChars = maxUserChars;
        }

        public int getMaxSystemChars() {
            return maxSystemChars;
        }

        public void setMaxSystemChars(int maxSystemChars) {
            this.maxSystemChars = maxSystemChars;
        }

        public int getMaxTokensPerRequest() {
            return maxTokensPerRequest;
        }

        public void setMaxTokensPerRequest(int maxTokensPerRequest) {
            this.maxTokensPerRequest = maxTokensPerRequest;
        }
    }

    /** 配额限流配置。 */
    public static class QuotaConfig {
        private boolean enabled = true;
        private long dailyTokensPerApp = 200_000L;
        private long sandboxDailyTokens = 20_000L;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public long getDailyTokensPerApp() {
            return dailyTokensPerApp;
        }

        public void setDailyTokensPerApp(long dailyTokensPerApp) {
            this.dailyTokensPerApp = dailyTokensPerApp;
        }

        public long getSandboxDailyTokens() {
            return sandboxDailyTokens;
        }

        public void setSandboxDailyTokens(long sandboxDailyTokens) {
            this.sandboxDailyTokens = sandboxDailyTokens;
        }
    }
}
