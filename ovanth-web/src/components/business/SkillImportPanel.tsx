import type { FileSkillPreviewItem } from '@/api';
import { Button } from '@/components/ui/Button';
import { Checkbox } from '@/components/ui/Checkbox';
import { DataTable, type Column } from '@/components/ui/DataTable';
import { EmptyState } from '@/components/ui/EmptyState';
import { StatusTag } from '@/components/ui/StatusTag';
import { SKILL_TYPE_OPTIONS } from '@/constants/options';
import { optionLabel } from '@/lib/format';

export type SkillImportPanelProps = {
  items: FileSkillPreviewItem[];
  /** 勾选状态，key 为 String(item.index) */
  selection: Record<string, boolean>;
  onToggle: (index: number, checked: boolean) => void;
  onPreview: () => void;
  onClear: () => void;
  onImport: () => void;
  selectedCount: number;
  /** 解析 / 导入进行中 */
  busy: boolean;
  /** 没有可导入项时禁用「导入选中项」 */
  disabled: boolean;
};

/**
 * 从文件导入能力：预览 / 清空 / 导入 + 候选勾选表格。
 * ⚠️ 勾选默认值表达式 `selection[index] ?? (valid && suggestedSelected)` 必须原样保留。
 */
export function SkillImportPanel({
  items,
  selection,
  onToggle,
  onPreview,
  onClear,
  onImport,
  selectedCount,
  busy,
  disabled,
}: SkillImportPanelProps) {
  const isChecked = (item: FileSkillPreviewItem): boolean =>
    selection[String(item.index)] ?? (item.valid && item.suggestedSelected);

  const columns: Column<FileSkillPreviewItem>[] = [
    {
      key: 'selected',
      title: '选中',
      width: 56,
      nowrap: true,
      render: (row) => (
        <Checkbox
          checked={isChecked(row)}
          disabled={!row.valid}
          onChange={(event) => onToggle(row.index, event.target.checked)}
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
    <div className="flex flex-col gap-3">
      <div className="flex flex-wrap items-center gap-2">
        <Button size="sm" onClick={onPreview} loading={busy}>
          {busy ? '解析中' : '预览导入'}
        </Button>
        <Button size="sm" variant="secondary" onClick={onClear}>
          清空预览
        </Button>
        <Button size="sm" variant="success" onClick={onImport} disabled={disabled || busy}>
          导入选中项
        </Button>
        <span className="text-sm text-ink-500">已选 {selectedCount} 项</span>
      </div>

      {items.length ? (
        <DataTable
          columns={columns}
          rows={items}
          rowKey={(row) => `${row.index}-${row.skillKey}`}
          size="sm"
          empty="没有可导入的能力候选"
        />
      ) : (
        <EmptyState title="先点击「预览导入」解析文件内容" compact />
      )}
    </div>
  );
}
