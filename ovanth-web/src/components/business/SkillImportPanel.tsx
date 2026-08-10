import type { FileItem, FileSkillPreviewItem } from '@/api';
import { Button } from '@/components/ui/Button';
import { Checkbox } from '@/components/ui/Checkbox';
import { DataTable, type Column } from '@/components/ui/DataTable';
import { EmptyState } from '@/components/ui/EmptyState';
import { StatusTag } from '@/components/ui/StatusTag';
import { SKILL_TYPE_OPTIONS } from '@/constants/options';
import { optionLabel } from '@/lib/format';

export type PreviewGroup = {
  /** 解析出来的文件，用于上方分组展示与定位 */
  file: FileItem;
  items: FileSkillPreviewItem[];
};

/**
 * 复合 key：${fileId}#${index}。同一文件内 index 由后端保证唯一，跨文件再加 fileId 保证不冲突。
 */
export const previewKey = (fileId: string, index: number): string => `${fileId}#${index}`;

export type SkillImportPanelProps = {
  /**
   * 多文件预览结果：每个文件独立的预览分组；
   * 单文件场景下也可以传只有一个元素的数组，便于同一组件复用。
   */
  groups: PreviewGroup[];
  selection: Record<string, boolean>;
  onToggle: (fileId: string, index: number, checked: boolean) => void;
  onPreview: () => void;
  onClear: () => void;
  onImport: () => void;
  selectedCount: number;
  busy: boolean;
  disabled: boolean;
};

/**
 * 多文件 → 能力中心 批量导入面板：整组预览 / 全文件勾选 / 批量导入。
 * - 顶部展示每个文件的「原始名」与候选项数；
 * - 候选表格前用「选中」checkbox 控制单条勾选；
 * - 解析 / 导入按钮一直可用，导入为「按文件分别落库」。
 */
export function SkillImportPanel({
  groups,
  selection,
  onToggle,
  onPreview,
  onClear,
  onImport,
  selectedCount,
  busy,
  disabled,
}: SkillImportPanelProps) {
  const isChecked = (fileId: string, item: FileSkillPreviewItem): boolean =>
    selection[previewKey(fileId, item.index)] ?? (item.valid && item.suggestedSelected);

  const fileNameOf = (g: PreviewGroup): string =>
    g.file.displayName || g.file.originalName || g.file.fileId;

  return (
    <div className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center gap-2">
        <Button size="sm" onClick={onPreview} loading={busy}>
          {busy ? '解析中' : '批量预览导入'}
        </Button>
        <Button size="sm" variant="secondary" onClick={onClear} disabled={busy}>
          清空预览
        </Button>
        <Button
          size="sm"
          variant="success"
          onClick={onImport}
          disabled={disabled || busy || selectedCount === 0}
        >
          导入选中项（{selectedCount}）
        </Button>
      </div>

      {groups.length === 0 ? (
        <EmptyState title="先在文件列表上勾选文件，再点击「批量预览导入」" compact />
      ) : (
        <div className="flex flex-col gap-4">
          {groups.map((group) => {
            const columns: Column<FileSkillPreviewItem>[] = [
              {
                key: 'selected',
                title: '选中',
                width: 56,
                nowrap: true,
                render: (row) => (
                  <Checkbox
                    checked={isChecked(group.file.fileId, row)}
                    disabled={!row.valid}
                    onChange={(event) =>
                      onToggle(group.file.fileId, row.index, event.target.checked)
                    }
                  />
                ),
              },
              {
                key: 'skillKey',
                title: '编号',
                render: (row) => (
                  <code className="font-mono text-sm text-ink-900">{row.skillKey}</code>
                ),
              },
              { key: 'skillName', title: '名称', render: (row) => row.skillName },
              {
                key: 'skillType',
                title: '用途',
                nowrap: true,
                render: (row) => optionLabel(SKILL_TYPE_OPTIONS, row.skillType),
              },
              { key: 'version', title: '版本', nowrap: true, render: (row) => row.version },
              {
                key: 'valid',
                title: '状态',
                nowrap: true,
                render: (row) => (
                  <StatusTag tone={row.valid ? 'success' : 'warning'} size="sm">
                    {row.valid ? '可导入' : '需要修正'}
                  </StatusTag>
                ),
              },
              {
                key: 'reason',
                title: '说明',
                render: (row) => (
                  <span className="text-ink-500">{row.reason || row.description || '-'}</span>
                ),
              },
            ];

            return (
              <div key={group.file.fileId} className="flex flex-col gap-2">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="text-sm font-medium text-ink-700">{fileNameOf(group)}</span>
                  <span className="text-xs text-ink-400">
                    共 {group.items.length} 个候选，{group.items.filter((i) => i.valid).length} 个可导入
                  </span>
                </div>
                <DataTable
                  columns={columns}
                  rows={group.items}
                  rowKey={(row) => `${group.file.fileId}-${row.index}-${row.skillKey}`}
                  size="sm"
                  empty="该文件没有可导入候选"
                />
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
