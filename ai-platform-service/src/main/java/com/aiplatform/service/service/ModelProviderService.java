package com.aiplatform.service.service;

import com.aiplatform.service.config.AiProperties;
import com.aiplatform.service.model.ModelProvider;
import com.aiplatform.service.repository.ModelProviderRepository;
import com.aiplatform.service.security.RequestScope;
import com.aiplatform.service.security.RequestScopeFilter;
import com.aiplatform.service.security.SecretProtector;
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

    public ResolvedProvider resolve() {
        RequestScope scope = RequestScopeFilter.current();
        return repository.findDefault(scope.tenantId())
                .map(p -> new ResolvedProvider(p.baseUrl(), p.model(), secrets.decrypt(p.encryptedApiKey()),
                        p.maxTokens(), p.temperature(), p.timeoutSeconds()))
                .orElse(new ResolvedProvider(defaults.getBaseUrl(), defaults.getModel(), defaults.getApiKey(),
                        defaults.getMaxTokens(), defaults.getTemperature(), defaults.getTimeoutSeconds()));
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

    public record ResolvedProvider(String baseUrl, String model, String apiKey,
                                   int maxTokens, double temperature, int timeoutSeconds) {
    }

    public record ProviderCommand(String name, String providerType, String baseUrl, String model, String apiKey,
                                  boolean enabled, boolean defaultProvider, int maxTokens,
                                  double temperature, int timeoutSeconds) {
    }
}
