package com.ovanth.service.file.storage;

import com.ovanth.service.config.PlatformProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 本地存储提供者测试（设计 T02 验收标准）：
 * 路径穿越防护、LOCAL/LOCAL_ABS 双模式、sha256 与 size 实测、幂等删除。
 */
class LocalStorageProviderTest {

    @TempDir
    Path tempDir;

    private LocalStorageProvider provider;

    @BeforeEach
    void setUp() {
        PlatformProperties properties = new PlatformProperties();
        properties.setFileStorageDir(tempDir.toString());
        provider = new LocalStorageProvider(properties);
    }

    @Test
    void putStoresRelativePathAndReturnsMeasuredSizeAndSha256() throws Exception {
        String content = "hello ovanth file";
        StoredObject stored = provider.put(
                new StorageKey("tenant-a", "file123", "报告.txt"),
                new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)),
                "text/plain");

        assertThat(stored.storageType()).isEqualTo("LOCAL");
        assertThat(stored.relativePath()).startsWith("tenant-a/");
        assertThat(stored.relativePath()).doesNotContain("..").doesNotContain(":");
        assertThat(stored.relativePath()).doesNotContain("报告"); // 原始文件名不进路径
        assertThat(stored.sizeBytes()).isEqualTo(content.getBytes(StandardCharsets.UTF_8).length);

        String expectedSha256 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(content.getBytes(StandardCharsets.UTF_8)));
        assertThat(stored.checksumSha256()).isEqualTo(expectedSha256);

        // 落盘文件存在且内容一致
        Path file = tempDir.resolve(stored.relativePath()).normalize();
        assertThat(Files.exists(file)).isTrue();
        assertThat(Files.readString(file)).isEqualTo(content);
    }

    @Test
    void openRoundTripsContent() throws Exception {
        provider.put(new StorageKey("t1", "f1", "a.txt"),
                new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8)), "text/plain");
        StoredObject stored = provider.put(new StorageKey("t1", "f1", "a.txt"),
                new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8)), "text/plain");
        try (InputStream in = provider.open(stored)) {
            assertThat(new String(in.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("abc");
        }
    }

    @Test
    void rejectsPathTraversalOnLocalRelativePath() throws IOException {
        // 构造一个 LOCAL 引用，relativePath 逃逸存储根
        StoredObject evil = new StoredObject("LOCAL", "../../etc/passwd", 0, null);
        assertThatThrownBy(() -> provider.open(evil))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("escapes storage root");

        StoredObject evilAbsolute = new StoredObject("LOCAL", "/etc/passwd", 0, null);
        assertThatThrownBy(() -> provider.open(evilAbsolute))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void localAbsReadsLegacyAbsolutePathWithoutRootCheck() throws Exception {
        Path outside = Files.createTempFile("legacy-abs", ".txt");
        Files.writeString(outside, "legacy content");
        try {
            StoredObject ref = new StoredObject("LOCAL_ABS", outside.toString(), 0, null);
            try (InputStream in = provider.open(ref)) {
                assertThat(new String(in.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("legacy content");
            }
            assertThat(provider.exists(ref)).isTrue();
            provider.delete(ref);
            assertThat(provider.exists(ref)).isFalse();
        } finally {
            Files.deleteIfExists(outside);
        }
    }

    @Test
    void deleteIsIdempotent() throws Exception {
        StoredObject stored = provider.put(new StorageKey("t1", "f1", "a.txt"),
                new ByteArrayInputStream("x".getBytes(StandardCharsets.UTF_8)), "text/plain");
        provider.delete(stored);
        provider.delete(stored); // 第二次不抛异常
        assertThat(provider.exists(stored)).isFalse();
    }

    @Test
    void unsupportedStorageTypeThrows() {
        StoredObject bad = new StoredObject("S3", "x/y.txt", 0, null);
        assertThatThrownBy(() -> provider.open(bad))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unsupported storage type");
    }
}
