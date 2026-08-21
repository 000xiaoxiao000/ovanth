package com.ovanth.service.service;

import com.ovanth.service.config.AiProperties;
import com.ovanth.service.model.ModelProvider;
import com.ovanth.service.repository.ModelProviderRepository;
import com.ovanth.service.platform.tenant.TenantContext;
import com.ovanth.service.security.SecretProtector;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
public class ModelProviderService {

    private final ModelProviderRepository repository;
    private final SecretProtector secrets;
    private final AiProperties defaults;

    public ModelProviderService(ModelProviderRepository repository, SecretProtector secrets, AiProperties defaults) {
        this.repository = repository;
        this.secrets = secrets;
        this.defaults = defaults;
    }

    public List<ModelProvider> list(String tenantId) {
        return repository.list(tenantId);
    }

    /**
     * 按名称查询已保存的访问密钥明文。
     * 供前端显隐切换时回显真实密钥；不存在或未设置时返回 null。
     */
    public String getSecret(String tenantId, String name) {
        return repository.findByName(tenantId, name.trim())
                .map(stored -> secrets.decrypt(stored.encryptedApiKey()))
                .orElse(null);
    }

    public ResolvedProvider resolve() {
        return repository.findDefault(TenantContext.currentTenant())
                .map(p -> new ResolvedProvider(p.baseUrl(), p.model(), secrets.decrypt(p.encryptedApiKey()),
                        p.maxTokens(), p.temperature(), p.timeoutSeconds()))
                .orElse(new ResolvedProvider(defaults.getBaseUrl(), defaults.getModel(), defaults.getApiKey(),
                        defaults.getMaxTokens(), defaults.getTemperature(), defaults.getTimeoutSeconds()));
    }

    /**
     * 按业务线指定的模型 provider id 解析 provider；未指定或不存在时退化为租户默认 provider。
     * 供 AgentRunner 在「业务线 × 模型」维度路由生成请求。
     */
    public ResolvedProvider resolve(Long modelProviderId) {
        if (modelProviderId != null) {
            return repository.findById(TenantContext.currentTenant(), modelProviderId)
                    .map(p -> new ResolvedProvider(p.baseUrl(), p.model(), secrets.decrypt(p.encryptedApiKey()),
                            p.maxTokens(), p.temperature(), p.timeoutSeconds()))
                    .orElseGet(this::resolve);
        }
        return resolve();
    }

    /** 解析实际生效的模型 provider id：请求指定且存在则用，否则用租户默认。 */
    public Long resolveId(Long requested) {
        String tenant = TenantContext.currentTenant();
        if (requested != null && repository.findById(tenant, requested).isPresent()) {
            return requested;
        }
        return repository.findDefault(tenant).map(ModelProviderRepository.StoredProvider::id).orElse(null);
    }

    public void save(String tenantId, ProviderCommand command) {
        if (!StringUtils.hasText(command.name()) || !StringUtils.hasText(command.baseUrl())
                || !StringUtils.hasText(command.model())) {
            throw new IllegalArgumentException("name, baseUrl and model are required");
        }
        repository.save(tenantId, command.name().trim(), command.providerType(), command.baseUrl().trim(),
                command.model().trim(), secrets.encrypt(command.apiKey()), command.enabled(),
                command.defaultProvider(), command.maxTokens(), command.temperature(), command.timeoutSeconds());
    }

    /**
     * 保存并返回最新的模型设定视图。
     * apiKey 字段返回解密后的明文，便于前端在保存成功后立即回显真实密钥；
     * 列表接口 (list) 出于安全考虑不返回明文，仅返回 apiKeyConfigured 标记。
     */
    public ModelProviderView saveAndReturn(String tenantId, ProviderCommand command) {
        save(tenantId, command);
        return repository.findByName(tenantId, command.name().trim())
                .map(stored -> new ModelProviderView(
                        stored.id(), stored.tenantId(), stored.name(), stored.providerType(),
                        stored.baseUrl(), stored.model(),
                        secrets.decrypt(stored.encryptedApiKey()),
                        stored.encryptedApiKey() != null, stored.enabled(),
                        stored.defaultProvider(), stored.maxTokens(),
                        stored.temperature(), stored.timeoutSeconds()))
                .orElseThrow(() -> new IllegalStateException("provider not found after save: " + command.name()));
    }

    /**
     * 带明文 apiKey 的模型设定视图，仅用于保存成功后的回显，不会在列表接口中返回。
     */
    public record ModelProviderView(Long id, String tenantId, String name, String providerType,
                                    String baseUrl, String model, String apiKey, boolean apiKeyConfigured,
                                    boolean enabled, boolean defaultProvider, int maxTokens,
                                    double temperature, int timeoutSeconds) {
    }

    public record ResolvedProvider(String baseUrl, String model, String apiKey,
                                   int maxTokens, double temperature, int timeoutSeconds) {
    }

    public record ProviderCommand(String name, String providerType, String baseUrl, String model, String apiKey,
                                  boolean enabled, boolean defaultProvider, int maxTokens,
                                  double temperature, int timeoutSeconds) {
    }
}
