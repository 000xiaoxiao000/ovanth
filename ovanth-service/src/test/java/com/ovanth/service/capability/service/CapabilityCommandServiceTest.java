package com.ovanth.service.capability.service;

import com.ovanth.service.capability.domain.Capability;
import com.ovanth.service.capability.domain.CapabilityKind;
import com.ovanth.service.capability.domain.CapabilityVersion;
import com.ovanth.service.capability.domain.VersionStatus;
import com.ovanth.service.capability.domain.exception.VersionNotFoundException;
import com.ovanth.service.capability.dto.CapabilityVersionUpsertRequest;
import com.ovanth.service.capability.repository.CapabilityRepository;
import com.ovanth.service.capability.repository.CapabilityVersionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 能力写服务测试（设计 T03 验收标准）：
 * 发布 = 2 条 UPDATE；归档当前版本自动切换；发布归档版本被拒。
 */
@ExtendWith(MockitoExtension.class)
class CapabilityCommandServiceTest {

    @Mock
    private CapabilityRepository capabilityRepository;
    @Mock
    private CapabilityVersionRepository versionRepository;
    @Mock
    private CapabilityValidator validator;
    @Mock
    private CapabilityCatalogService catalogService;

    private CapabilityCommandService commandService;

    @BeforeEach
    void setUp() {
        commandService = new CapabilityCommandService(capabilityRepository, versionRepository, validator, catalogService);
    }

    @Test
    void publishUpdatesVersionStatusAndCurrentPointer() {
        Capability capability = capability("skill_a", 10L);
        CapabilityVersion target = version(100L, "v2", VersionStatus.DRAFT);
        when(catalogService.findByKeyOrThrow("default", "skill_a")).thenReturn(capability);
        when(versionRepository.findBySkillAndVersion(10L, "v2")).thenReturn(Optional.of(target));

        commandService.publish("default", "skill_a", "v2");

        verify(versionRepository).updateStatus(100L, VersionStatus.PUBLISHED);
        verify(capabilityRepository).updateCurrentVersion("default", "skill_a", 100L);
    }

    @Test
    void publishArchivedVersionIsRejectedWithoutSideEffects() {
        Capability capability = capability("skill_a", 10L);
        CapabilityVersion target = version(100L, "v1", VersionStatus.ARCHIVED);
        when(catalogService.findByKeyOrThrow("default", "skill_a")).thenReturn(capability);
        when(versionRepository.findBySkillAndVersion(10L, "v1")).thenReturn(Optional.of(target));

        assertThatThrownBy(() -> commandService.publish("default", "skill_a", "v1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("archived version cannot be published");

        verify(versionRepository, never()).updateStatus(anyLong(), org.mockito.ArgumentMatchers.any());
        verify(capabilityRepository, never()).updateCurrentVersion(eq("default"), eq("skill_a"), anyLong());
    }

    @Test
    void publishMissingVersionThrowsVersionNotFound() {
        when(catalogService.findByKeyOrThrow("default", "skill_a"))
                .thenReturn(capability("skill_a", 10L));
        when(versionRepository.findBySkillAndVersion(10L, "v9")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> commandService.publish("default", "skill_a", "v9"))
                .isInstanceOf(VersionNotFoundException.class);
    }

    @Test
    void saveExistingPublishedVersionUpdatesContent() {
        Capability capability = capability("skill_a", 100L);
        CapabilityVersion target = version(100L, "v1", VersionStatus.PUBLISHED);
        when(catalogService.findByKeyOrThrow("default", "skill_a")).thenReturn(capability);
        when(versionRepository.findBySkillAndVersion(10L, "v1")).thenReturn(Optional.of(target));

        commandService.saveVersion("default", "skill_a",
                new CapabilityVersionUpsertRequest("v1", "新指令", null, null, null,
                        null, null, null, false));

        verify(versionRepository).updateContent(argThat(v ->
                v.id().equals(100L)
                        && v.status() == VersionStatus.PUBLISHED
                        && "新指令".equals(v.instruction())));
    }

    @Test
    void archiveCurrentVersionAutoSwitchesToLatestOtherPublished() {
        Capability capability = capability("skill_a", 200L); // current = v2
        CapabilityVersion v2 = version(200L, "v2", VersionStatus.PUBLISHED);
        CapabilityVersion v1 = version(100L, "v1", VersionStatus.PUBLISHED);
        when(catalogService.findByKeyOrThrow("default", "skill_a")).thenReturn(capability);
        when(versionRepository.findBySkillAndVersion(10L, "v2")).thenReturn(Optional.of(v2));
        when(versionRepository.listBySkill(10L)).thenReturn(List.of(v2, v1));

        commandService.archive("default", "skill_a", "v2");

        verify(capabilityRepository).updateCurrentVersion("default", "skill_a", 100L);
        verify(versionRepository).updateStatus(200L, VersionStatus.ARCHIVED);
    }

    @Test
    void archiveCurrentVersionSetsCurrentNullWhenNoOtherPublished() {
        Capability capability = capability("skill_a", 200L);
        CapabilityVersion v2 = version(200L, "v2", VersionStatus.PUBLISHED);
        CapabilityVersion draft = version(300L, "v3", VersionStatus.DRAFT);
        when(catalogService.findByKeyOrThrow("default", "skill_a")).thenReturn(capability);
        when(versionRepository.findBySkillAndVersion(10L, "v2")).thenReturn(Optional.of(v2));
        when(versionRepository.listBySkill(10L)).thenReturn(List.of(v2, draft));

        commandService.archive("default", "skill_a", "v2");

        verify(capabilityRepository).updateCurrentVersion("default", "skill_a", null);
        verify(versionRepository).updateStatus(200L, VersionStatus.ARCHIVED);
    }

    @Test
    void archiveNonCurrentVersionDoesNotTouchCurrentPointer() {
        Capability capability = capability("skill_a", 100L); // current = v1
        CapabilityVersion v1 = version(100L, "v1", VersionStatus.PUBLISHED);
        CapabilityVersion v2 = version(200L, "v2", VersionStatus.PUBLISHED);
        when(catalogService.findByKeyOrThrow("default", "skill_a")).thenReturn(capability);
        when(versionRepository.findBySkillAndVersion(10L, "v2")).thenReturn(Optional.of(v2));

        commandService.archive("default", "skill_a", "v2");

        verify(capabilityRepository, never()).updateCurrentVersion(eq("default"), eq("skill_a"), anyLong());
        verify(versionRepository).updateStatus(200L, VersionStatus.ARCHIVED);
    }

    private Capability capability(String key, Long currentVersionId) {
        return new Capability(10L, "default", key, key, CapabilityKind.PROMPT, null, true,
                currentVersionId, null, null);
    }

    private CapabilityVersion version(Long id, String version, VersionStatus status) {
        return new CapabilityVersion(id, "default", 10L, version, status,
                "指令", null, null, null, com.ovanth.service.capability.domain.VersionSource.MANUAL,
                null, null, null, null, null);
    }
}
