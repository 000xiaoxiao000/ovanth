package com.ovanth.service.llm.cache;

import com.ovanth.service.config.PlatformProperties;
import com.ovanth.service.llm.ModelClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 结果 / 语义缓存：相同（或语义相似）prompt 命中缓存直接返回，零 token 消耗。
 *
 * <p>精确匹配：对 (租户 + 业务线 + 模型 + 归一化 prompt) 取 SHA-256 作为键；
 * 语义匹配：开启后，对 prompt 做 3-gram 切词，用 Jaccard 相似度在缓存条目中找最相近者，
 * 超过阈值即视为命中（v1 近似方案，不依赖独立向量库）。</p>
 *
 * <p>只缓存真实模型输出（{@link ModelClient.GenerationResult#hasUsage()} 为真），降级/兜底文本不入缓存。
 * 命中时返回的 {@link CacheOutcome#savedPromptTokens()} / {@link CacheOutcome#savedCompletionTokens()}
 * 用于量化“省下的 token”，计入 ROI。</p>
 */
@Component
public class ResponseCache {

    private static final Logger log = LoggerFactory.getLogger(ResponseCache.class);

    private final PlatformProperties props;
    private final ConcurrentHashMap<String, Entry> exact = new ConcurrentHashMap<>();

    public ResponseCache(PlatformProperties props) {
        this.props = props;
    }

    public record CacheOutcome(ModelClient.GenerationResult result, boolean hit,
                              long savedPromptTokens, long savedCompletionTokens) {
    }

    public CacheOutcome getOrCompute(String tenantId, String applicationId, String model,
                                    String system, String user,
                                    Supplier<ModelClient.GenerationResult> supplier) {
        PlatformProperties.ResponseCacheConfig cfg = props.getResponseCache();
        if (!cfg.isEnabled()) {
            return new CacheOutcome(supplier.get(), false, 0, 0);
        }
        long now = Instant.now().getEpochSecond();
        String norm = normalize(system) + "\n@@\n" + normalize(user);
        String exactKey = digest(tenantId + "|" + applicationId + "|" + model + "|" + norm);

        Entry hit = exact.get(exactKey);
        if (hit != null && hit.expireAt > now) {
            return hitOutcome(hit, model, norm.length());
        }

        if (cfg.isSemanticEnabled()) {
            Set<String> qShingles = shingles(norm);
            Entry best = null;
            double bestScore = 0;
            for (Entry e : exact.values()) {
                if (e.expireAt <= now) {
                    continue;
                }
                double j = jaccard(qShingles, e.shingles);
                if (j >= cfg.getSemanticThreshold() && j > bestScore) {
                    best = e;
                    bestScore = j;
                }
            }
            if (best != null) {
                return hitOutcome(best, model, norm.length());
            }
        }

        ModelClient.GenerationResult result = supplier.get();
        if (result.hasUsage()) {
            long cachedCompletion = result.completionTokens() != null ? result.completionTokens() : 0L;
            Entry e = new Entry(result.text(), now + cfg.getTtlSeconds(), cachedCompletion, shingles(norm));
            exact.put(exactKey, e);
            if (exact.size() > cfg.getMaxEntries()) {
                exact.keySet().remove(exact.keySet().stream().findAny().orElse(null));
            }
        }
        return new CacheOutcome(result, false, 0, 0);
    }

    private CacheOutcome hitOutcome(Entry hit, String model, int normLength) {
        long savedPrompt = estimateTokens(normLength);
        return new CacheOutcome(new ModelClient.GenerationResult(hit.text, model, null, null),
                true, savedPrompt, hit.cachedCompletionTokens);
    }

    private static String normalize(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\r\n", "\n").strip().toLowerCase(Locale.ROOT);
    }

    private static long estimateTokens(long chars) {
        return Math.max(0, chars / 4);
    }

    private static String digest(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] b = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte x : b) {
                sb.append(Character.forDigit((x >> 4) & 0xf, 16)).append(Character.forDigit(x & 0xf, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(s.hashCode());
        }
    }

    private static Set<String> shingles(String text) {
        Set<String> set = new HashSet<>();
        String[] words = text.split("\\s+");
        for (int i = 0; i + 2 < words.length; i++) {
            set.add(words[i] + " " + words[i + 1] + " " + words[i + 2]);
        }
        if (set.isEmpty() && words.length > 0) {
            set.add(words[0]);
        }
        return set;
    }

    private static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        int inter = 0;
        for (String s : a) {
            if (b.contains(s)) {
                inter++;
            }
        }
        int union = a.size() + b.size() - inter;
        return union == 0 ? 0 : (double) inter / union;
    }

    private static class Entry {
        final String text;
        final long expireAt;
        final long cachedCompletionTokens;
        final Set<String> shingles;

        Entry(String text, long expireAt, long cachedCompletionTokens, Set<String> shingles) {
            this.text = text;
            this.expireAt = expireAt;
            this.cachedCompletionTokens = cachedCompletionTokens;
            this.shingles = shingles;
        }
    }
}
