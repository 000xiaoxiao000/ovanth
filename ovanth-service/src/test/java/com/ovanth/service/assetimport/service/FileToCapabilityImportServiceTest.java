package com.ovanth.service.assetimport.service;

import com.ovanth.service.assetimport.dto.ImportItem;
import com.ovanth.service.assetimport.dto.ImportPreviewItem;
import com.ovanth.service.assetimport.dto.ImportPreviewResponse;
import com.ovanth.service.assetimport.dto.ImportRequest;
import com.ovanth.service.assetimport.dto.ImportResultResponse;
import com.ovanth.service.capability.domain.CapabilityKind;
import com.ovanth.service.capability.domain.VersionSource;
import com.ovanth.service.capability.dto.CapabilityUpsertRequest;
import com.ovanth.service.capability.dto.CapabilityVersionUpsertRequest;
import com.ovanth.service.capability.service.CapabilityCommandService;
import com.ovanth.service.file.service.FileContentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 导入编排测试（设计 T05 验收标准）：
 * valid=false 项 rejected 且不落库；有效项写入 source_type=FILE_IMPORT / source_file_id / source_digest。
 */
@ExtendWith(MockitoExtension.class)
class FileToCapabilityImportServiceTest {

    @Mock
    private FileContentService fileContentService;
    @Mock
    private CapabilityCommandService commandService;
    @Mock
    private CapabilityDocumentParser parser;

    private FileToCapabilityImportService importService;

    @BeforeEach
    void setUp() {
        importService = new FileToCapabilityImportService(fileContentService, commandService, parser);
    }

    @Test
    void previewParsesFileContent() throws IOException {
        when(fileContentService.readText("tenant-a", "file-1")).thenReturn("[{\"skillKey\":\"s1\"}]");
        when(fileContentService.displayName("tenant-a", "file-1")).thenReturn("导入清单.json");
        when(parser.parse("[{\"skillKey\":\"s1\"}]", "导入清单.json"))
                .thenReturn(List.of(new ImportPreviewItem(1, "s1", "s1", CapabilityKind.PROMPT,
                        null, "指令", null, null, "v1", true, true, null, true)));

        ImportPreviewResponse preview = importService.preview("tenant-a", "file-1");

        assertThat(preview.fileName()).isEqualTo("导入清单.json");
        assertThat(preview.items()).hasSize(1);
    }

    @Test
    void importRejectsInvalidItemsAndPersistsOnlyValidOnes() throws IOException {
        when(fileContentService.readText("tenant-a", "file-1")).thenReturn("{}");
        when(fileContentService.digest("tenant-a", "file-1")).thenReturn("digest123");

        ImportItem valid = new ImportItem(true, "good_skill", "好能力", CapabilityKind.PROMPT,
                null, "指令内容", null, null, "v1", true);
        ImportItem invalid = new ImportItem(true, "bad_skill", "坏能力", CapabilityKind.PROMPT,
                null, null, null, null, "v1", true); // 缺 instruction

        ImportResultResponse result = importService.importSelected("tenant-a", "file-1",
                new ImportRequest(List.of(valid, invalid)));

        assertThat(result.imported()).isEqualTo(1);
        assertThat(result.items()).hasSize(2);
        assertThat(result.items().get(0).status()).isEqualTo("saved");
        assertThat(result.items().get(1).status()).isEqualTo("rejected");
        assertThat(result.items().get(1).reason()).contains("instruction");

        // 有效项：先建主档再存版本，携带溯源
        ArgumentCaptor<CapabilityUpsertRequest> metaCaptor = ArgumentCaptor.forClass(CapabilityUpsertRequest.class);
        verify(commandService).createOrUpdate(eq("tenant-a"), metaCaptor.capture());
        assertThat(metaCaptor.getValue().skillKey()).isEqualTo("good_skill");

        ArgumentCaptor<CapabilityVersionUpsertRequest> versionCaptor = ArgumentCaptor.forClass(CapabilityVersionUpsertRequest.class);
        verify(commandService).saveVersion(eq("tenant-a"), eq("good_skill"), versionCaptor.capture());
        assertThat(versionCaptor.getValue().sourceType()).isEqualTo(VersionSource.FILE_IMPORT);
        assertThat(versionCaptor.getValue().sourceFileId()).isEqualTo("file-1");
        assertThat(versionCaptor.getValue().sourceDigest()).isEqualTo("digest123");
        assertThat(versionCaptor.getValue().publish()).isTrue();

        // 无效项绝不落库
        verify(commandService, never()).createOrUpdate(eq("tenant-a"),
                org.mockito.ArgumentMatchers.argThat(req -> req != null && "bad_skill".equals(req.skillKey())));
        verify(commandService, never()).saveVersion(eq("tenant-a"), eq("bad_skill"),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void importSkipsUnselectedItems() throws IOException {
        when(fileContentService.readText("tenant-a", "file-1")).thenReturn("{}");
        when(fileContentService.digest("tenant-a", "file-1")).thenReturn("d");

        ImportItem unselected = new ImportItem(false, "skip_skill", "跳过", CapabilityKind.PROMPT,
                null, "指令", null, null, "v1", true);

        ImportResultResponse result = importService.importSelected("tenant-a", "file-1",
                new ImportRequest(List.of(unselected)));

        assertThat(result.imported()).isZero();
        verify(commandService, never()).createOrUpdate(eq("tenant-a"),
                org.mockito.ArgumentMatchers.any());
        verify(commandService, never()).saveVersion(eq("tenant-a"), eq("skip_skill"),
                org.mockito.ArgumentMatchers.any());
    }
}
