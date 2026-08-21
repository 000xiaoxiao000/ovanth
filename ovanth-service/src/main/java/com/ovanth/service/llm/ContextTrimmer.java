package com.ovanth.service.llm;

import com.ovanth.service.config.PlatformProperties;
import org.springframework.stereotype.Component;

/**
 * 上下文裁剪：在真正调用模型前，对系统提示与用户消息做长度裁剪，控制单次请求的 token 预算。
 *
 * <p>裁剪是“非破坏性”的——只截断过长文本并追加标记，不改变语义完整性判断；
 * 返回的 {@code savedTokens} 用于量化“裁剪省下的 token”，计入 ROI。</p>
 */
@Component
public class ContextTrimmer {

    private final PlatformProperties props;

    public ContextTrimmer(PlatformProperties props) {
        this.props = props;
    }

    public record TrimResult(String system, String user, long savedChars, long savedTokens) {
    }

    public TrimResult trim(String system, String user) {
        PlatformProperties.ContextTrimConfig cfg = props.getContextTrim();
        if (!cfg.isEnabled()) {
            return new TrimResult(system, user, 0, 0);
        }
        String ts = system;
        String tu = user;
        long before = len(system) + len(user);
        if (ts != null && ts.length() > cfg.getMaxSystemChars()) {
            ts = ts.substring(0, cfg.getMaxSystemChars()) + "\n[system prompt truncated]";
        }
        if (tu != null && tu.length() > cfg.getMaxUserChars()) {
            tu = tu.substring(0, cfg.getMaxUserChars()) + "\n[user message truncated]";
        }
        long after = len(ts) + len(tu);
        if (cfg.getMaxTokensPerRequest() > 0) {
            long estTokens = estimateTokens(after);
            if (estTokens > cfg.getMaxTokensPerRequest() && tu != null) {
                long overflowChars = (estTokens - cfg.getMaxTokensPerRequest()) * 4L;
                int keep = Math.max(0, tu.length() - (int) overflowChars);
                tu = tu.substring(0, keep) + "\n[user message truncated]";
                after = len(ts) + len(tu);
            }
        }
        long savedChars = Math.max(0, before - after);
        return new TrimResult(ts, tu, savedChars, estimateTokens(savedChars));
    }

    private static long len(String s) {
        return s == null ? 0 : s.length();
    }

    private static long estimateTokens(long chars) {
        return Math.max(0, chars / 4);
    }
}
