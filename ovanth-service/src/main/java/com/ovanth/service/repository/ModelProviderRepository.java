package com.ovanth.service.repository;

import com.ovanth.service.model.ModelProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@SuppressWarnings({"SqlResolve", "SqlNoDataSourceInspection"})
public class ModelProviderRepository {

    private static final String TABLE = "ovanth.model_provider";
    private final JdbcTemplate jdbc;

    public ModelProviderRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<ModelProvider> list(String tenantId) {
        return jdbc.query("SELECT * FROM " + TABLE + " WHERE tenant_id = ? ORDER BY is_default DESC, name",
                (rs, rowNum) -> new ModelProvider(
                        rs.getLong("id"), rs.getString("tenant_id"), rs.getString("name"),
                        rs.getString("provider_type"), rs.getString("base_url"), rs.getString("model"),
                        rs.getString("api_key_ciphertext") != null, rs.getBoolean("enabled"),
                        rs.getBoolean("is_default"), rs.getInt("max_tokens"),
                        rs.getDouble("temperature"), rs.getInt("timeout_seconds"),
                        rs.getObject("updated_at", Instant.class)), tenantId);
    }

    public Optional<StoredProvider> findDefault(String tenantId) {
        List<StoredProvider> providers = jdbc.query(
                "SELECT * FROM " + TABLE + " WHERE tenant_id = ? AND enabled = TRUE ORDER BY is_default DESC, id LIMIT 1",
                (rs, rowNum) -> new StoredProvider(
                        rs.getLong("id"), rs.getString("tenant_id"), rs.getString("name"),
                        rs.getString("provider_type"), rs.getString("base_url"), rs.getString("model"),
                        rs.getString("api_key_ciphertext"), rs.getInt("max_tokens"),
                        rs.getDouble("temperature"), rs.getInt("timeout_seconds"),
                        rs.getBoolean("enabled"), rs.getBoolean("is_default")), tenantId);
        return providers.stream().findFirst();
    }

    public Optional<StoredProvider> findByName(String tenantId, String name) {
        List<StoredProvider> providers = jdbc.query(
                "SELECT * FROM " + TABLE + " WHERE tenant_id = ? AND name = ?",
                (rs, rowNum) -> new StoredProvider(
                        rs.getLong("id"), rs.getString("tenant_id"), rs.getString("name"),
                        rs.getString("provider_type"), rs.getString("base_url"), rs.getString("model"),
                        rs.getString("api_key_ciphertext"), rs.getInt("max_tokens"),
                        rs.getDouble("temperature"), rs.getInt("timeout_seconds"),
                        rs.getBoolean("enabled"), rs.getBoolean("is_default")), tenantId, name);
        return providers.stream().findFirst();
    }

    public Optional<StoredProvider> findById(String tenantId, Long id) {
        List<StoredProvider> providers = jdbc.query(
                "SELECT * FROM " + TABLE + " WHERE tenant_id = ? AND id = ?",
                (rs, rowNum) -> new StoredProvider(
                        rs.getLong("id"), rs.getString("tenant_id"), rs.getString("name"),
                        rs.getString("provider_type"), rs.getString("base_url"), rs.getString("model"),
                        rs.getString("api_key_ciphertext"), rs.getInt("max_tokens"),
                        rs.getDouble("temperature"), rs.getInt("timeout_seconds"),
                        rs.getBoolean("enabled"), rs.getBoolean("is_default")), tenantId, id);
        return providers.stream().findFirst();
    }

    public void save(String tenantId, String name, String providerType, String baseUrl, String model,
                     String encryptedKey, boolean enabled, boolean defaultProvider,
                     int maxTokens, double temperature, int timeoutSeconds) {
        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + TABLE + " WHERE tenant_id = ? AND name = ?",
                Integer.class, tenantId, name);
        if (existing != null && existing > 0) {
            jdbc.update("UPDATE " + TABLE + " " +
                            "SET provider_type = ?, base_url = ?, model = ?, " +
                            "api_key_ciphertext = COALESCE(?, api_key_ciphertext), " +
                            "enabled = ?, is_default = ?, max_tokens = ?, " +
                            "temperature = ?, timeout_seconds = ?, updated_at = CURRENT_TIMESTAMP " +
                            "WHERE tenant_id = ? AND name = ?",
                    providerType, baseUrl, model, encryptedKey, enabled,
                    defaultProvider, maxTokens, temperature, timeoutSeconds, tenantId, name);
        } else {
            jdbc.update("INSERT INTO " + TABLE + " " +
                            "(tenant_id, name, provider_type, base_url, model, api_key_ciphertext, " +
                            "enabled, is_default, max_tokens, temperature, timeout_seconds, updated_at) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                    tenantId, name, providerType, baseUrl, model, encryptedKey, enabled,
                    defaultProvider, maxTokens, temperature, timeoutSeconds);
        }
        if (defaultProvider) {
            jdbc.update("UPDATE " + TABLE + " SET is_default = FALSE WHERE tenant_id = ? AND name <> ?",
                    tenantId, name);
        }
    }

    public record StoredProvider(Long id, String tenantId, String name, String providerType,
                                 String baseUrl, String model, String encryptedApiKey,
                                 int maxTokens, double temperature, int timeoutSeconds,
                                 boolean enabled, boolean defaultProvider) {
    }
}
