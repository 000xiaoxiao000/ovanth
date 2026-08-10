import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import type { FileItem, FileSkillImportItem, FileSkillPreviewItem } from '@/api';
import { Card } from '@/components/ui/Card';
import { ConfirmDialog } from '@/components/ui/ConfirmDialog';
import { SearchBar } from '@/components/ui/SearchBar';
import { FileDetailPanel } from '@/components/business/FileDetailPanel';
import { FileTable } from '@/components/business/FileTable';
import { FileUploader } from '@/components/business/FileUploader';
import { SkillImportPanel } from '@/components/business/SkillImportPanel';
import { PAGE_SIZE_OPTIONS } from '@/constants/options';
import { useConsole } from '@/context/ConsoleContext';
import { usePageRefresh } from '@/context/PageRefreshContext';
import { useToast } from '@/context/ToastContext';
import { useAsyncAction } from '@/hooks/useAsyncAction';
import { useListView } from '@/hooks/useListView';
import { friendlyError } from '@/lib/format';
import {
  deleteFile as deleteFileRequest,
  downloadFile as downloadFileRequest,
  importSkills,
  listFiles,
  previewSkillImport,
  updateFile,
  uploadFiles,
  type FileFormValue,
} from '@/services/fileService';

const DEFAULT_FILE_FORM: FileFormValue = {
  displayName: '',
  description: '',
  tags: '',
  enabled: true,
};

/**
 * 文件中心：上传 / 列表 / 详情编辑 / 下载 / 删除 / 从文件导入能力。
 *
 * 对齐原实现的高风险点：
 * - `refreshFiles` 尽量保持当前选中文件，否则回落 `data[0]`，并同步回填 `fileForm`；
 * - 上传使用 FormData 并 append 空的 description / tags（见 fileService）；
 * - 文件输入框上传后清空 value（见 Dropzone）；
 * - 勾选默认值 `selection[index] ?? (valid && suggestedSelected)`。
 */
export function FilesPage() {
  const { ctx } = useConsole();
  const { notify } = useToast();
  const { register } = usePageRefresh();
  const { loading, run } = useAsyncAction();
  const [searchParams] = useSearchParams();

  const [files, setFiles] = useState<FileItem[]>([]);
  const [selectedFileId, setSelectedFileId] = useState<string>(
    () => searchParams.get('fileId') || '',
  );
  const [selectedFile, setSelectedFile] = useState<FileItem | null>(null);
  const [fileForm, setFileForm] = useState<FileFormValue>({ ...DEFAULT_FILE_FORM });
  const [skillPreview, setSkillPreview] = useState<FileSkillPreviewItem[]>([]);
  const [skillImportSelection, setSkillImportSelection] = useState<Record<string, boolean>>({});
  const [importing, setImporting] = useState<boolean>(false);
  const [pendingDelete, setPendingDelete] = useState<FileItem | null>(null);

  /** 用 ref 保存当前选中，避免 refreshFiles 的引用随选中变化而触发重复请求 */
  const selectedFileIdRef = useRef<string>(selectedFileId);
  useEffect(() => {
    selectedFileIdRef.current = selectedFileId;
  }, [selectedFileId]);

  /** 与原 refreshFiles 完全一致：保持选中 → 回落首项 → 回填表单 */
  const refreshFiles = useCallback(async () => {
    await run(
      async () => {
        const data = await listFiles(ctx);
        setFiles(data);
        const current = data.find((item) => item.fileId === selectedFileIdRef.current) || data[0] || null;
        setSelectedFile(current);
        setSelectedFileId(current?.fileId || '');
        selectedFileIdRef.current = current?.fileId || '';
        setFileForm((prev) =>
          current
            ? {
                displayName: current.displayName || '',
                description: current.description || '',
                tags: current.tags || '',
                enabled: current.enabled,
              }
            : prev,
        );
      },
      { onError: () => setFiles([]) },
    );
  }, [ctx, run]);

  useEffect(() => {
    void refreshFiles();
  }, [refreshFiles]);

  useEffect(() => register(() => refreshFiles()), [register, refreshFiles]);

  /** 点击行 / 「编辑」：切换选中文件并清空上一份预览结果（与原 loadFileById 一致） */
  const handleSelectFile = useCallback(
    (fileId: string) => {
      const target = files.find((item) => item.fileId === fileId) || null;
      setSelectedFileId(fileId);
      selectedFileIdRef.current = fileId;
      setSelectedFile(target);
      setSkillPreview([]);
      setSkillImportSelection({});
      if (target) {
        setFileForm({
          displayName: target.displayName || '',
          description: target.description || '',
          tags: target.tags || '',
          enabled: target.enabled,
        });
      }
    },
    [files],
  );

  const handleUpload = useCallback(
    async (inputFiles: FileList | File[]) => {
      const list = Array.from(inputFiles);
      if (!list.length) return;
      await run(async () => {
        const uploaded = await uploadFiles(ctx, list);
        notify(`已上传 ${uploaded.length} 个文件`, 'ok');
        await refreshFiles();
      });
    },
    [ctx, notify, refreshFiles, run],
  );

  const handleSaveFile = useCallback(async () => {
    if (!selectedFile) return;
    await run(async () => {
      await updateFile(ctx, selectedFile.fileId, fileForm);
      notify('文件已更新', 'ok');
      await refreshFiles();
    });
  }, [ctx, fileForm, notify, refreshFiles, run, selectedFile]);

  const handleDownload = useCallback(
    async (file: FileItem) => {
      await run(async () => {
        await downloadFileRequest(ctx, file);
      });
    },
    [ctx, run],
  );

  const handleConfirmDelete = useCallback(async () => {
    const target = pendingDelete;
    if (!target) return;
    setPendingDelete(null);
    await run(async () => {
      await deleteFileRequest(ctx, target.fileId);
      notify('文件已删除', 'ok');
      await refreshFiles();
    });
  }, [ctx, notify, pendingDelete, refreshFiles, run]);

  /** 解析文件中的能力候选（与原 previewSkillImport 一致：同时把该文件设为选中） */
  const handlePreviewImport = useCallback(
    async (file: FileItem) => {
      setImporting(true);
      setSelectedFileId(file.fileId);
      selectedFileIdRef.current = file.fileId;
      setSelectedFile(file);
      setFileForm({
        displayName: file.displayName || '',
        description: file.description || '',
        tags: file.tags || '',
        enabled: file.enabled,
      });
      try {
        const data = await previewSkillImport(ctx, file.fileId);
        const items = data.items || [];
        setSkillPreview(items);
        setSkillImportSelection(
          Object.fromEntries(
            items.map((item) => [String(item.index), item.valid && item.suggestedSelected]),
          ),
        );
        notify(`已解析 ${items.length} 个能力候选`, 'ok');
      } catch (error) {
        setSkillPreview([]);
        setSkillImportSelection({});
        notify(friendlyError(error), 'err');
      } finally {
        setImporting(false);
      }
    },
    [ctx, notify],
  );

  const handleClearPreview = useCallback(() => {
    setSkillPreview([]);
    setSkillImportSelection({});
  }, []);

  const handleToggleSelection = useCallback((index: number, checked: boolean) => {
    setSkillImportSelection((prev) => ({ ...prev, [String(index)]: checked }));
  }, []);

  /** 已选数量：与原实现同一个默认勾选表达式 */
  const selectedImportCount = useMemo(
    () =>
      skillPreview.filter(
        (item) =>
          skillImportSelection[String(item.index)] ?? (item.valid && item.suggestedSelected),
      ).length,
    [skillPreview, skillImportSelection],
  );

  const handleImportSelected = useCallback(async () => {
    if (!selectedFile) return;
    const items: FileSkillImportItem[] = skillPreview
      .filter(
        (item) =>
          skillImportSelection[String(item.index)] ?? (item.valid && item.suggestedSelected),
      )
      .map((item) => ({
        selected: true,
        skillKey: item.skillKey,
        skillName: item.skillName,
        skillType: item.skillType,
        description: item.description || null,
        instruction: item.instruction || null,
        toolPolicy: item.toolPolicy || null,
        flowConfig: item.flowConfig || null,
        version: item.version,
        enabled: item.enabled,
      }));
    if (!items.length) {
      notify('请选择至少一个能力候选', 'err');
      return;
    }
    setImporting(true);
    try {
      const result = await importSkills(ctx, selectedFile.fileId, items);
      notify(`已导入 ${result.imported} 个能力`, 'ok');
    } catch (error) {
      notify(friendlyError(error), 'err');
    } finally {
      setImporting(false);
    }
  }, [ctx, notify, selectedFile, skillImportSelection, skillPreview]);

  const view = useListView<FileItem>('files', files, (item) => [
    item.fileId,
    item.displayName,
    item.originalName,
    item.contentType,
    item.description,
    item.tags,
  ]);

  return (
    <>
      <div className="grid grid-cols-1 gap-4 xl:grid-cols-[minmax(0,1fr)_440px]">
        <div className="flex min-w-0 flex-col gap-4">
          <Card title="上传文件">
            <FileUploader
              onUpload={(inputFiles) => void handleUpload(inputFiles)}
              onRefresh={() => void refreshFiles()}
              uploading={loading}
            />
          </Card>

          <Card title="文件列表">
            <SearchBar
              className="mb-3"
              value={view.state.search}
              onChange={(value) => view.setState({ search: value, page: 1 })}
              placeholder="搜索文件名、标签、说明"
              pageSize={view.state.pageSize}
              onPageSizeChange={(size) => view.setState({ pageSize: size, page: 1 })}
              pageSizeOptions={PAGE_SIZE_OPTIONS}
              total={view.total}
              start={view.start}
              end={view.end}
              currentPage={view.currentPage}
              pageCount={view.pageCount}
              onPageChange={(page) => view.setState({ page })}
            />
            <FileTable
              rows={view.items}
              loading={loading && !files.length}
              selectedFileId={selectedFileId}
              importing={importing}
              onEdit={handleSelectFile}
              onImport={(file) => void handlePreviewImport(file)}
              onDownload={(file) => void handleDownload(file)}
              onDelete={(file) => setPendingDelete(file)}
            />
          </Card>
        </div>

        <div className="flex min-w-0 flex-col gap-4 xl:self-start">
          <Card title="文件详情">
            <FileDetailPanel
              file={selectedFile}
              form={fileForm}
              onChange={(patch) => setFileForm((prev) => ({ ...prev, ...patch }))}
              onSubmit={() => void handleSaveFile()}
              saving={loading}
            />
          </Card>

          {selectedFile ? (
            <Card title="导入到能力中心">
              <SkillImportPanel
                items={skillPreview}
                selection={skillImportSelection}
                onToggle={handleToggleSelection}
                onPreview={() => void handlePreviewImport(selectedFile)}
                onClear={handleClearPreview}
                onImport={() => void handleImportSelected()}
                selectedCount={selectedImportCount}
                busy={importing}
                disabled={!skillPreview.length}
              />
            </Card>
          ) : null}
        </div>
      </div>

      <ConfirmDialog
        open={Boolean(pendingDelete)}
        title="确认删除文件"
        description={`确定删除「${pendingDelete?.displayName || pendingDelete?.originalName || ''}」吗？删除后不可恢复。`}
        confirmText="删除"
        onConfirm={() => void handleConfirmDelete()}
        onCancel={() => setPendingDelete(null)}
      />
    </>
  );
}
