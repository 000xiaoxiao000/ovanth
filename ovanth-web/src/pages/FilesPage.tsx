import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import type { FileItem, FileSkillImportItem, FileSkillPreviewItem } from '@/api';
import { Card } from '@/components/ui/Card';
import { ConfirmDialog } from '@/components/ui/ConfirmDialog';
import { ListFilterBar } from '@/components/ui/ListFilterBar';
import { FileDetailPanel } from '@/components/business/FileDetailPanel';
import { FileTable } from '@/components/business/FileTable';
import { FileUploader } from '@/components/business/FileUploader';
import {
  SkillImportPanel,
  previewKey,
  type PreviewGroup,
} from '@/components/business/SkillImportPanel';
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
 * 文件中心：上传 / 列表（多选）/ 详情编辑 / 下载 / 删除 / 批量从文件导入能力。
 *
 * 设计要点：
 * - 文件列表支持 checkbox 多选与「全部/已启用/已停用」tab 过滤，避免逐行滚动；
 * - 选中多个文件后点「批量预览导入」会按文件逐个解析并合并展示在右侧导入面板；
 * - 「导入选中项」按文件分组调用 importSkills，全部成功才整体提示，避免一次性大事务。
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
  /** 批量预解析结果按 fileId 分组 */
  const [previewGroups, setPreviewGroups] = useState<PreviewGroup[]>([]);
  const [skillImportSelection, setSkillImportSelection] = useState<Record<string, boolean>>({});
  const [importing, setImporting] = useState<boolean>(false);
  /** 批量勾选的文件集合 */
  const [batchSelection, setBatchSelection] = useState<Set<string>>(() => new Set());
  const [pendingDelete, setPendingDelete] = useState<FileItem | null>(null);
  /** 当前页是否部分勾选（用于表头 indeterminate） */
  const [pageHasPartialSelection, setPageHasPartialSelection] = useState<boolean>(false);

  /** tab 过滤：'all' | 'enabled' | 'disabled' */
  const [statusTab, setStatusTab] = useState<'all' | 'enabled' | 'disabled'>('all');

  /** 用 ref 保存当前选中，避免 refreshFiles 的引用随选中变化而触发重复请求 */
  const selectedFileIdRef = useRef<string>(selectedFileId);
  useEffect(() => {
    selectedFileIdRef.current = selectedFileId;
  }, [selectedFileId]);

  /** 用 ref 保存最新文件列表，避免 handleSelectFile 闭包里的 files 过期 */
  const filesRef = useRef<FileItem[]>(files);
  useEffect(() => {
    filesRef.current = files;
  }, [files]);

  /** 与原 refreshFiles 完全一致：保持选中 → 回落首项 → 回填表单 */
  const refreshFiles = useCallback(async () => {
    await run(
      async () => {
        const data = await listFiles(ctx);
        setFiles(data);
        const current =
          data.find((item) => item.fileId === selectedFileIdRef.current) || data[0] || null;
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
        // 清理已不存在的批量勾选项
        setBatchSelection((prev) => {
          const next = new Set<string>();
          prev.forEach((id) => {
            if (data.some((item) => item.fileId === id)) next.add(id);
          });
          return next;
        });
      },
      { onError: () => setFiles([]) },
    );
  }, [ctx, run]);

  useEffect(() => {
    void refreshFiles();
  }, [refreshFiles]);

  useEffect(() => register(() => refreshFiles()), [register, refreshFiles]);

  /** tab 过滤后的列表（再交给 useListView 做搜索 + 分页） */
  const preFilteredFiles = useMemo<FileItem[]>(() => {
    let list = files;
    if (statusTab === 'enabled') list = list.filter((item) => item.enabled);
    if (statusTab === 'disabled') list = list.filter((item) => !item.enabled);
    return list;
  }, [files, statusTab]);

  const view = useListView<FileItem>('files', preFilteredFiles, (item) => [
    item.fileId,
    item.displayName,
    item.originalName,
    item.contentType,
    item.description,
    item.tags,
  ]);

  // 状态顶部 tab 计数（基于原始 files）
  const statusCounts = useMemo(() => {
    let enabled = 0;
    let disabled = 0;
    for (const item of files) {
      if (item.enabled) enabled += 1;
      else disabled += 1;
    }
    return { all: files.length, enabled, disabled };
  }, [files]);

  // 当前页（view.items）的部分选择状态
  useEffect(() => {
    if (!view.items.length) {
      setPageHasPartialSelection(false);
      return;
    }
    const total = view.items.length;
    const sel = view.items.filter((row) => batchSelection.has(row.fileId)).length;
    setPageHasPartialSelection(sel > 0 && sel < total);
  }, [view.items, batchSelection]);

  /** 点击行 / 「编辑」：切换选中文件并清空上一份预览结果（与原 loadFileById 一致） */
  const handleSelectFile = useCallback((fileId: string) => {
    const target = filesRef.current.find((item) => item.fileId === fileId) || null;
    setSelectedFileId(fileId);
    selectedFileIdRef.current = fileId;
    setSelectedFile(target);
    setPreviewGroups([]);
    setSkillImportSelection({});
    if (target) {
      setFileForm({
        displayName: target.displayName || '',
        description: target.description || '',
        tags: target.tags || '',
        enabled: target.enabled,
      });
    }
  }, []);

  const handleToggleBatch = useCallback((fileId: string, checked: boolean) => {
    setBatchSelection((prev) => {
      const next = new Set(prev);
      if (checked) next.add(fileId);
      else next.delete(fileId);
      return next;
    });
  }, []);

  const handleToggleSelectAll = useCallback(
    (checked: boolean) => {
      setBatchSelection((prev) => {
        const next = new Set(prev);
        for (const row of view.items) {
          if (checked) next.add(row.fileId);
          else next.delete(row.fileId);
        }
        return next;
      });
    },
    [view.items],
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

  /**
   * 单文件预览导入入口：从行操作按钮触发，仍保留原行为，
   * 但复用 batchSelection / previewGroups 数据结构。
   * 同时自动把该文件加入 batchSelection，确保切走/取消时不会被下面的 effect 清掉。
   */
  const handlePreviewSingle = useCallback(
    async (file: FileItem) => {
      setBatchSelection((prev) => {
        const next = new Set(prev);
        next.add(file.fileId);
        return next;
      });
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
        setPreviewGroups((prev) => {
          const filtered = prev.filter((g) => g.file.fileId !== file.fileId);
          return [...filtered, { file, items }];
        });
        setSkillImportSelection((prev) => {
          const next = { ...prev };
          // 把旧勾选里和当前文件有关的清掉，再用新表达式设置
          // 用同样的 previewKey 字符串
          // eslint-disable-next-line @typescript-eslint/no-dynamic-delete
          Object.keys(next).forEach((k) => {
            if (k.startsWith(`${file.fileId}#`)) delete next[k];
          });
          for (const item of items) {
            next[previewKey(file.fileId, item.index)] = item.valid && item.suggestedSelected;
          }
          return next;
        });
        notify(`已解析 ${items.length} 个能力候选`, 'ok');
      } catch (error) {
        setPreviewGroups((prev) => prev.filter((g) => g.file.fileId !== file.fileId));
        notify(friendlyError(error), 'err');
      } finally {
        setImporting(false);
      }
    },
    [ctx, notify],
  );

  /** 批量预览：把当前勾选文件中「仍存在」的文件逐个解析并并入预览分组 */
  const handlePreviewBatch = useCallback(async () => {
    const targets = files.filter((f) => batchSelection.has(f.fileId));
    if (targets.length === 0) {
      notify('请先在文件列表上勾选至少一个文件', 'err');
      return;
    }
    setImporting(true);
    try {
      const settled = await Promise.allSettled(
        targets.map(async (file) => {
          const data = await previewSkillImport(ctx, file.fileId);
          return { file, items: (data.items || []) as FileSkillPreviewItem[] };
        }),
      );
      const groups: PreviewGroup[] = [];
      const errors: string[] = [];
      for (const r of settled) {
        if (r.status === 'fulfilled') groups.push(r.value);
        else errors.push(friendlyError(r.reason));
      }
      setPreviewGroups(groups);
      setSkillImportSelection(
        Object.fromEntries(
          groups.flatMap((g) =>
            g.items.map((item) => [
              previewKey(g.file.fileId, item.index),
              item.valid && item.suggestedSelected,
            ]),
          ),
        ),
      );
      notify(`已解析 ${groups.length} 个文件，共 ${groups.reduce((s, g) => s + g.items.length, 0)} 个候选`, 'ok');
      if (errors.length) {
        notify(`其中 ${errors.length} 个文件解析失败：${errors[0]}`, 'err');
      }
    } finally {
      setImporting(false);
    }
  }, [batchSelection, ctx, files, notify]);

  const handleClearPreview = useCallback(() => {
    setPreviewGroups([]);
    setSkillImportSelection({});
  }, []);

  const handleToggleSelection = useCallback(
    (fileId: string, index: number, checked: boolean) => {
      setSkillImportSelection((prev) => ({
        ...prev,
        [previewKey(fileId, index)]: checked,
      }));
    },
    [],
  );

  /** 已选数量：与原实现同一个默认勾选表达式 */
  const selectedImportCount = useMemo(() => {
    let count = 0;
    for (const group of previewGroups) {
      for (const item of group.items) {
        const fallback = item.valid && item.suggestedSelected;
        const v = skillImportSelection[previewKey(group.file.fileId, item.index)];
        if ((v ?? fallback) === true) count += 1;
      }
    }
    return count;
  }, [previewGroups, skillImportSelection]);

  /** 批量导入：按 preview 分组分别调用 importSkills，全部完成后再统一提示 */
  const handleImportSelected = useCallback(async () => {
    if (!previewGroups.length) {
      notify('请先解析文件', 'err');
      return;
    }
    setImporting(true);
    try {
      let success = 0;
      let fail = 0;
      const messages: string[] = [];
      for (const group of previewGroups) {
        const items: FileSkillImportItem[] = group.items
          .filter((item) => {
            const fallback = item.valid && item.suggestedSelected;
            return (skillImportSelection[previewKey(group.file.fileId, item.index)] ?? fallback) === true;
          })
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
        if (!items.length) continue;
        try {
          const result = await importSkills(ctx, group.file.fileId, items);
          success += result.imported;
          messages.push(`${group.file.displayName || group.file.originalName}: ${result.imported}`);
        } catch (error) {
          fail += 1;
          messages.push(`${group.file.displayName || group.file.originalName}: 失败`);
          notify(friendlyError(error), 'err');
        }
      }
      if (success > 0) {
        notify(`已成功导入 ${success} 个能力（${fail} 个文件失败）`, 'ok');
      } else if (fail > 0) {
        notify('导入全部失败，请查看错误', 'err');
      } else {
        notify('没有可导入的能力（可能都没勾选）', 'err');
      }
    } finally {
      setImporting(false);
    }
  }, [ctx, notify, previewGroups, skillImportSelection]);

  // 当 batchSelection 变化时，自动清掉"已从批量勾选里移除且又没在详情选中"的旧预览分组。
  useEffect(() => {
    setPreviewGroups((prev) =>
      prev.filter(
        (g) => batchSelection.has(g.file.fileId) || g.file.fileId === selectedFileId,
      ),
    );
  }, [batchSelection, selectedFileId]);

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
            <ListFilterBar
              className="mb-3"
              search={view.state.search}
              onSearchChange={(value) => view.setState({ search: value, page: 1 })}
              searchPlaceholder="搜索文件名、标签、说明"
              pageSize={view.state.pageSize}
              onPageSizeChange={(size) => view.setState({ pageSize: size, page: 1 })}
              pageSizeOptions={PAGE_SIZE_OPTIONS}
              total={view.total}
              start={view.start}
              end={view.end}
              currentPage={view.currentPage}
              pageCount={view.pageCount}
              onPageChange={(page) => view.setState({ page })}
              tabs={[
                { value: 'all', label: '全部', count: statusCounts.all },
                { value: 'enabled', label: '已启用', count: statusCounts.enabled },
                { value: 'disabled', label: '已停用', count: statusCounts.disabled },
              ]}
              activeTab={statusTab}
              onTabChange={(value) => {
                setStatusTab(value as typeof statusTab);
                view.setState({ page: 1 });
              }}
              actions={
                <span className="text-xs text-ink-500">
                  已选 {batchSelection.size} / 共 {view.total} 个文件
                </span>
              }
            />
            <FileTable
              rows={view.items}
              loading={loading && !files.length}
              selectedFileId={selectedFileId}
              batchSelection={batchSelection}
              onToggleBatch={handleToggleBatch}
              onToggleSelectAll={handleToggleSelectAll}
              selectAllIndeterminate={pageHasPartialSelection}
              importing={importing}
              onEdit={handleSelectFile}
              onImport={(file) => void handlePreviewSingle(file)}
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

          <Card
            title="导入到能力中心"
            extra={
              <span className="text-xs text-ink-400">
                支持批量解析 {batchSelection.size} 个文件并按组导入
              </span>
            }
          >
            <SkillImportPanel
              groups={previewGroups}
              selection={skillImportSelection}
              onToggle={handleToggleSelection}
              onPreview={() => void handlePreviewBatch()}
              onClear={handleClearPreview}
              onImport={() => void handleImportSelected()}
              selectedCount={selectedImportCount}
              busy={importing}
              disabled={previewGroups.length === 0}
            />
          </Card>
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
