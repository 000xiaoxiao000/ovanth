package com.ovanth.service.file.storage;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 存储提供者注册表（设计 §6.1 / §10.1）。按 {@code type()} 派发，缺省取
 * {@link StorageProperties#getType()} 对应的 provider。
 */
@Component
public class StorageProviderRegistry {

    private final Map<String, StorageProvider> providers = new LinkedHashMap<>();
    private final StorageProperties properties;

    public StorageProviderRegistry(List<StorageProvider> providerList, StorageProperties properties) {
        this.properties = properties;
        for (StorageProvider provider : providerList) {
            providers.put(provider.type(), provider);
        }
    }

    public StorageProvider forType(String storageType) {
        if (storageType == null || storageType.isBlank()) {
            return defaultProvider();
        }
        StorageProvider provider = providers.get(storageType.trim());
        if (provider == null) {
            throw new IllegalArgumentException("unsupported storage type: " + storageType);
        }
        return provider;
    }

    public StorageProvider defaultProvider() {
        String type = properties.getType();
        StorageProvider provider = providers.get(type);
        if (provider == null) {
            throw new IllegalStateException("default storage provider not found: " + type);
        }
        return provider;
    }
}
