package com.ovanth.service.file.service;

import com.ovanth.service.file.domain.AssetFile;
import com.ovanth.service.file.domain.FileStatus;
import com.ovanth.service.file.domain.StorageRef;
import com.ovanth.service.file.domain.exception.FileNotFoundException;
import com.ovanth.service.file.dto.FileSummary;
import com.ovanth.service.file.repository.AssetFileRepository;
import com.ovanth.service.file.storage.StorageKey;
import com.ovanth.service.file.storage.StorageProperties;
import com.ovanth.service.file.storage.StorageProvider;
import com.ovanth.service.file.storage.StorageProviderRegistry;
import com.ovanth.service.file.storage.StoredObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 文件服务测试（设计 T02 验收标准）：
 * 两阶段落库（先 PENDING 后 ACTIVE）、写盘失败补偿、markActive 失败补偿删除、
 * 跨租户访问返回 404（不触碰磁盘）。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssetFileServiceTest {

    @Mock
    private AssetFileRepository repository;
    @Mock
    private StorageProviderRegistry storageRegistry;
    @Mock
    private StorageProvider provider;
    @Mock
    private StorageProperties storageProperties;

    private AssetFileService service;

    @BeforeEach
    void setUp() {
        service = new AssetFileService(repository, storageRegistry, storageProperties);
        when(storageRegistry.defaultProvider()).thenReturn(provider);
        when(storageProperties.getMaxFileSize()).thenReturn("20MB");
    }

    @Test
    void uploadFollowsTwoPhaseInsertPendingThenMarkActive() throws Exception {
        MockMultipartFile file = new MockMultipartFile("files", "report.txt", "text/plain", "hello".getBytes());
        StoredObject stored = new StoredObject("LOCAL", "tenant-a/202608/abc.txt", 5, "sha256hash");
        when(provider.put(any(StorageKey.class), any(InputStream.class), eq("text/plain")))
                .thenReturn(stored);
        AssetFile active = assetFile("abc", "report.txt", stored, FileStatus.ACTIVE);
        when(repository.findActive(eq("tenant-a"), anyString())).thenReturn(Optional.of(active));

        FileSummary summary = service.upload("tenant-a", file, null);

        verify(repository).insertPending(eq("tenant-a"), any(AssetFile.class));
        verify(repository).markActive(eq("tenant-a"), anyString(),
                eq(new StorageRef("LOCAL", "tenant-a/202608/abc.txt", "sha256hash")), eq(5L));
        assertThat(summary.fileId()).isEqualTo("abc");
        assertThat(summary.checksumSha256()).isEqualTo("sha256hash");
    }

    @Test
    void uploadFailsOnStoragePutAndCompensatesByPurgingPendingRow() throws Exception {
        MockMultipartFile file = new MockMultipartFile("files", "a.txt", "text/plain", "x".getBytes());
        when(provider.put(any(StorageKey.class), any(InputStream.class), anyString()))
                .thenThrow(new IOException("disk full"));

        assertThatThrownBy(() -> service.upload("tenant-a", file, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("storage write failed");

        verify(repository).insertPending(eq("tenant-a"), any(AssetFile.class));
        verify(repository).purge(eq("tenant-a"), anyString());
        verify(repository, never()).markActive(anyString(), anyString(), any(), anyLong());
    }

    @Test
    void uploadCompensatesByDeletingStoredObjectWhenMarkActiveFails() throws Exception {
        MockMultipartFile file = new MockMultipartFile("files", "a.txt", "text/plain", "x".getBytes());
        StoredObject stored = new StoredObject("LOCAL", "tenant-a/202608/abc.txt", 1, "h");
        when(provider.put(any(StorageKey.class), any(InputStream.class), eq("text/plain")))
                .thenReturn(stored);
        when(storageRegistry.forType("LOCAL")).thenReturn(provider);
        org.mockito.Mockito.doThrow(new RuntimeException("db down"))
                .when(repository).markActive(eq("tenant-a"), anyString(), any(StorageRef.class), anyLong());

        assertThatThrownBy(() -> service.upload("tenant-a", file, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("file activation failed");

        verify(provider).delete(eq(stored));
        verify(repository).purge(eq("tenant-a"), anyString());
    }

    @Test
    void uploadRejectsOversizedFileWithoutTouchingStorage() throws Exception {
        MockMultipartFile file = new MockMultipartFile("files", "big.bin", "application/octet-stream", new byte[2048]);
        when(storageProperties.getMaxFileSize()).thenReturn("1KB");

        assertThatThrownBy(() -> service.upload("tenant-a", file, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds max size");

        verify(repository, never()).insertPending(anyString(), any());
        verify(provider, never()).put(any(), any(), anyString());
    }

    @Test
    void crossTenantAccessThrowsFileNotFoundAndNeverTouchesDisk() throws Exception {
        when(repository.findActive("tenant-a", "file-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findActiveOrThrow("tenant-a", "file-1"))
                .isInstanceOf(FileNotFoundException.class);

        verify(provider, never()).open(any());
    }

    @Test
    void deleteMarksDeletedThenPurgesAndDeletesStorage() throws Exception {
        StoredObject stored = new StoredObject("LOCAL", "tenant-a/202608/abc.txt", 5, "h");
        AssetFile file = assetFile("abc", "a.txt", stored, FileStatus.ACTIVE);
        when(repository.findActive("tenant-a", "abc")).thenReturn(Optional.of(file));
        when(storageRegistry.forType("LOCAL")).thenReturn(provider);

        service.delete("tenant-a", "abc");

        verify(repository).markDeleted("tenant-a", "abc");
        verify(provider).delete(eq(stored));
        verify(repository).purge("tenant-a", "abc");
    }

    private AssetFile assetFile(String fileId, String name, StoredObject stored, FileStatus status) {
        return new AssetFile(1L, "tenant-a", fileId, name, name, "text/plain", stored.sizeBytes(),
                status, new StorageRef(stored.storageType(), stored.relativePath(), stored.checksumSha256()),
                null, null, true, OffsetDateTime.now(), OffsetDateTime.now());
    }
}
