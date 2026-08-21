package com.ovanth.service.llm;

import com.ovanth.service.config.PlatformProperties;
import com.ovanth.service.model.AiTaskRequest;
import com.ovanth.service.service.ModelProviderService;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 模型分级路由：把不同复杂度的任务路由到不同模型档位（cheap / standard / premium）。
 *
 * <p>复用默认 provider 的 baseUrl / apiKey / 温度 / maxTokens，仅替换 {@code model} 名，
 * 因此要求目标档位模型与默认 provider 同源（如 DeepSeek 的 chat / reasoner 共用一份凭证）。
 * 若某档位未配置模型，则退化为默认模型（不改变行为）。</p>
 *
 * <p>路由优先级：请求显式 {@code context.modelTier} &gt; 命中 premium 关键词升 premium &gt; 意图映射 &gt; 默认档位。</p>
 */
@Component
public class ModelRouter {

    private final ModelProviderService providers;
    private final PlatformProperties props;

    public ModelRouter(ModelProviderService providers, PlatformProperties props) {
        this.providers = providers;
        this.props = props;
    }

    public record RoutedModel(ModelProviderService.ResolvedProvider provider, String tier, boolean cheaperThanDefault) {
    }

    public RoutedModel route(AiTaskRequest request, String forcedTier) {
        PlatformProperties.ModelRouterConfig cfg = props.getModelRouter();
        if (!cfg.isEnabled()) {
            return new RoutedModel(providers.resolve(), cfg.getDefaultTier(), false);
        }
        String tier = forcedTier != null && cfg.getTiers().containsKey(forcedTier)
                ? forcedTier : resolveTier(request, cfg);
        String model = cfg.getTiers().containsKey(tier)
                ? cfg.getTiers().get(tier).getModel() : providers.resolve().model();
        ModelProviderService.ResolvedProvider base = providers.resolve();
        ModelProviderService.ResolvedProvider routed = new ModelProviderService.ResolvedProvider(
                base.baseUrl(), model, base.apiKey(), base.maxTokens(), base.temperature(), base.timeoutSeconds());
        return new RoutedModel(routed, tier, isCheaperThanDefault(model));
    }

    private String resolveTier(AiTaskRequest req, PlatformProperties.ModelRouterConfig cfg) {
        String tier = cfg.getIntentTiers().getOrDefault(req.getIntent(), cfg.getDefaultTier());
        String user = text(req.getContext().get("user"), text(req.getContext().get("input"), ""));
        if (StringUtils.hasText(user)) {
            for (String kw : cfg.getPremiumKeywords()) {
                if (user.contains(kw)) {
                    tier = "premium";
                    break;
                }
            }
        }
        Object override = req.getContext().get("modelTier");
        if (override != null) {
            String o = String.valueOf(override);
            if (cfg.getTiers().containsKey(o)) {
                tier = o;
            }
        }
        return tier;
    }

    private boolean isCheaperThanDefault(String model) {
        PlatformProperties.ModelRouterConfig cfg = props.getModelRouter();
        String def = cfg.getTiers().containsKey(cfg.getDefaultTier())
                ? cfg.getTiers().get(cfg.getDefaultTier()).getModel() : null;
        if (def == null || def.equals(model)) {
            return false;
        }
        Double defPrice = pricePer1k(def);
        Double mPrice = pricePer1k(model);
        return defPrice != null && mPrice != null && mPrice < defPrice;
    }

    private Double pricePer1k(String model) {
        PlatformProperties.ModelPrice p = props.getTokenPricing().get(model);
        if (p == null) {
            return null;
        }
        return Math.max(p.inputCentPer1k(), p.outputCentPer1k());
    }

    private static String text(Object value, String fallback) {
        if (value == null || !StringUtils.hasText(String.valueOf(value))) {
            return fallback;
        }
        return String.valueOf(value);
    }
}
