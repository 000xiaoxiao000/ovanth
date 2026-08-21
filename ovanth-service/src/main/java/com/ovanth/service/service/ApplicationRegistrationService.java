package com.ovanth.service.service;

import com.ovanth.service.repository.ApplicationRegistryRepository;
import com.ovanth.service.security.TokenHash;
import org.springframework.stereotype.Service;

/**
 * 业务线接入凭证服务：负责令牌的生成、哈希存储与校验。
 *
 * <p>注册（/api/ai/register）、控制台「重置令牌」都会（重新）签发令牌；「吊销令牌」清空摘要。
 * 调用方每次请求携带明文令牌，由本服务比对摘要判断有效性。</p>
 */
@Service
public class ApplicationRegistrationService {

    private final ApplicationRegistryRepository registry;

    public ApplicationRegistrationService(ApplicationRegistryRepository registry) {
        this.registry = registry;
    }

    /** 业务线主动注册 / 重新注册，返回明文令牌（仅此一次，需业务线自行保存）。 */
    public String register(String tenantId, String applicationId, String name, String owner, String description) {
        String raw = TokenHash.generate();
        registry.register(tenantId, applicationId, name, description, owner, TokenHash.hash(raw));
        return raw;
    }

    /** 重置令牌：生成新令牌并恢复 ACTIVE，返回明文令牌。 */
    public String rotate(String tenantId, String applicationId) {
        String raw = TokenHash.generate();
        registry.rotateToken(tenantId, applicationId, TokenHash.hash(raw));
        return raw;
    }

    /** 吊销令牌：清空摘要，该业务线后续调用将被拒绝。 */
    public void revoke(String tenantId, String applicationId) {
        registry.revokeToken(tenantId, applicationId);
    }

    /** 校验调用方明文令牌是否与库中摘要匹配。 */
    public boolean verify(String tenantId, String applicationId, String rawToken) {
        return registry.find(tenantId, applicationId)
                .map(app -> TokenHash.matches(rawToken, app.getToken()))
                .orElse(false);
    }
}
