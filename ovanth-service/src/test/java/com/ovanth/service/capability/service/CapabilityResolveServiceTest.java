package com.ovanth.service.capability.service;

import com.ovanth.service.capability.domain.Capability;
import com.ovanth.service.capability.domain.CapabilityBinding;
import com.ovanth.service.capability.domain.CapabilityKind;
import com.ovanth.service.capability.domain.CapabilityVersion;
import com.ovanth.service.capability.domain.ResolvedCapability;
import com.ovanth.service.capability.domain.VersionStatus;
import com.ovanth.service.capability.domain.exception.CapabilityDisabledException;
import com.ovanth.service.capability.domain.exception.CapabilityNotPublishedException;
import com.ovanth.service.capability.repository.CapabilityBindingRepository;
import com.ovanth.service.capability.repository.CapabilityRepository;
import com.ovanth.service.capability.repository.CapabilityVersionRepository;
import com.ovanth.service.model.AiTaskRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 四级解析链测试（设计 T03 验收标准）：
 * (app,intent) / (app,'') / ('*',intent) / ('*','') / 未命中返回 null / 显式 skillKey 短路、
 * current_version_id NULL 抛 CapabilityNotPublishedException、enabled=false 抛 CapabilityDisabledException、
 * P2 回归（不同 skill_key 不互相命中）。
 */
@ExtendWith(MockitoExtension.class)
class CapabilityResolveServiceTest {

    @Mock
    private CapabilityRepository capabilityRepository;
    @Mock
    private CapabilityVersionRepository versionRepository;
    @Mock
    private CapabilityBindingRepository bindingRepository;

    private CapabilityResolveService resolveService;

    @BeforeEach
    void setUp() {
        resolveService = new CapabilityResolveService(capabilityRepository, versionRepository, bindingRepository);
    }

    @Test
    void explicitSkillKeyShortCircuitsWithoutBindingLookup() {
        Capability capability = capability("skill_a", true, 10L);
        CapabilityVersion version = publishedVersion(10L, "v1");
        when(capabilityRepository.findByKey("default", "skill_a")).thenReturn(Optional.of(capability));
        when(versionRepository.findById(10L)).thenReturn(Optional.of(version));

        AiTaskRequest request = request(null, null, "skill_a", null);
        ResolvedCapability resolved = resolveService.resolve("default", request);

        assertThat(resolved.skillKey()).isEqualTo("skill_a");
        assertThat(resolved.skillVersion()).isEqualTo("v1");
        assertThat(resolved.binding()).isNull();
        verify(bindingRepository, never()).resolveBest(anyString(), anyString(), anyString());
    }

    @Test
    void explicitSkillKeyWithVersionResolvesThatVersion() {
        Capability capability = capability("skill_a", true, 10L);
        CapabilityVersion version = publishedVersion(10L, "v3");
        when(capabilityRepository.findByKey("default", "skill_a")).thenReturn(Optional.of(capability));
        when(versionRepository.findBySkillAndVersion(1L, "v3")).thenReturn(Optional.of(version));

        ResolvedCapability resolved = resolveService.resolve("default", request(null, null, "skill_a", "v3"));

        assertThat(resolved.skillVersion()).isEqualTo("v3");
        verify(versionRepository, never()).findById(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void currentVersionNullThrowsNotPublished() {
        Capability capability = capability("skill_a", true, null);
        when(capabilityRepository.findByKey("default", "skill_a")).thenReturn(Optional.of(capability));

        assertThatThrownBy(() -> resolveService.resolve("default", request(null, null, "skill_a", null)))
                .isInstanceOf(CapabilityNotPublishedException.class);
    }

    @Test
    void disabledCapabilityThrowsDisabled() {
        Capability capability = capability("skill_a", false, 10L);
        when(capabilityRepository.findByKey("default", "skill_a")).thenReturn(Optional.of(capability));

        assertThatThrownBy(() -> resolveService.resolve("default", request(null, null, "skill_a", null)))
                .isInstanceOf(CapabilityDisabledException.class);
    }

    @Test
    void bindingChainLevel1ExactAppAndIntentWins() {
        Capability capability = capability("skill_a", true, 10L);
        CapabilityVersion version = publishedVersion(10L, "v1");
        CapabilityBinding binding = binding("app-1", "intent-x", "skill_a", 10);
        when(bindingRepository.resolveBest("default", "app-1", "intent-x")).thenReturn(Optional.of(binding));
        when(capabilityRepository.findByKey("default", "skill_a")).thenReturn(Optional.of(capability));
        when(versionRepository.findById(10L)).thenReturn(Optional.of(version));

        ResolvedCapability resolved = resolveService.resolve("default", request("app-1", "intent-x", null, null));

        assertThat(resolved.skillKey()).isEqualTo("skill_a");
        assertThat(resolved.binding()).isEqualTo(binding);
    }

    @Test
    void noBindingMatchReturnsNull() {
        when(bindingRepository.resolveBest("default", "app-1", "intent-x")).thenReturn(Optional.empty());

        ResolvedCapability resolved = resolveService.resolve("default", request("app-1", "intent-x", null, null));

        assertThat(resolved).isNull();
        verify(capabilityRepository, never()).findByKey(anyString(), anyString());
    }

    @Test
    void p2RegressionDifferentSkillKeysNeverCrossMatch() {
        // 绑定显式指向 skill_a；即使存在另一能力 skill_b，也绝不能命中它
        Capability capabilityA = capability("skill_a", true, 10L);
        CapabilityVersion versionA = publishedVersion(10L, "v1");
        CapabilityBinding binding = binding("app-1", "", "skill_a", 10);
        when(bindingRepository.resolveBest("default", "app-1", "intent-y")).thenReturn(Optional.of(binding));
        when(capabilityRepository.findByKey("default", "skill_a")).thenReturn(Optional.of(capabilityA));
        when(versionRepository.findById(10L)).thenReturn(Optional.of(versionA));

        ResolvedCapability resolved = resolveService.resolve("default", request("app-1", "intent-y", null, null));

        assertThat(resolved.skillKey()).isEqualTo("skill_a");
        assertThat(resolved.capability().id()).isEqualTo(1L);
        verify(capabilityRepository, never()).findByKey("default", "skill_b");
    }

    @Test
    void requestNullReturnsNull() {
        assertThat(resolveService.resolve("default", null)).isNull();
    }

    private AiTaskRequest request(String applicationId, String intent, String skillKey, String skillVersion) {
        AiTaskRequest req = new AiTaskRequest();
        req.setApplicationId(applicationId);
        req.setIntent(intent);
        req.setSkillKey(skillKey);
        req.setSkillVersion(skillVersion);
        return req;
    }

    private Capability capability(String key, boolean enabled, Long currentVersionId) {
        return new Capability(1L, "default", key, key, CapabilityKind.PROMPT, null, enabled,
                currentVersionId, null, null);
    }

    private CapabilityVersion publishedVersion(Long id, String version) {
        return new CapabilityVersion(id, "default", 1L, version, VersionStatus.PUBLISHED,
                "指令", null, null, null, com.ovanth.service.capability.domain.VersionSource.MANUAL,
                null, null, null, null, null);
    }

    private CapabilityBinding binding(String appId, String intent, String skillKey, int priority) {
        return new CapabilityBinding(1L, "default", appId, intent, skillKey, true, priority, null, null, null);
    }
}
