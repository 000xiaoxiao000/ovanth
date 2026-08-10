import type { CapabilitySummary } from '@/api';
import { Button } from '@/components/ui/Button';
import { Chip } from '@/components/ui/Chip';
import { DataTable, type Column } from '@/components/ui/DataTable';
import { StatusTag } from '@/components/ui/StatusTag';
import { SKILL_TYPE_OPTIONS } from '@/constants/options';
import { optionLabel } from '@/lib/format';

export type SkillTableProps = {
  rows: CapabilitySummary[];
  loading?: boolean;
  /** 查看某个能力的版本历史 */
  onOpenVersions: (skillKey: string) => void;
  /** 能力级启停（P11） */
  onToggleEnabled: (item: CapabilitySummary, enabled: boolean) => void;
  /** 删除整个能力 */
  onDelete: (item: CapabilitySummary) => void;
  empty?: string;
};

/** 能力主档列表：版本数 / 当前版本 / 启停 / 删除（发布移到版本表）。 */
export function SkillTable({
  rows,
  loading = false,
  onOpenVersions,
  onToggleEnabled,
  onDelete,
  empty = '当前空间还没有能力',
}: SkillTableProps) {
  const columns: Column<CapabilitySummary>[] = [
    {
      key: 'skillKey',
      title: '编号',
      render: (row) => (
        <div className="flex min-w-0 items-center gap-1.5">
          <code className="truncate font-mono text-sm text-ink-900" title={row.skillKey}>
            {row.skillKey}
          </code>
          {row.currentVersion ? <Chip>当前 v{row.currentVersion}</Chip> : null}
        </div>
      ),
    },
    { key: 'skillName', title: '名称', render: (row) => row.skillName },
    {
      key: 'skillType',
      title: '用途',
      nowrap: true,
      render: (row) => optionLabel(SKILL_TYPE_OPTIONS, row.skillType),
    },
    {
      key: 'versionCount',
      title: '版本数',
      nowrap: true,
      render: (row) => row.versionCount,
    },
    {
      key: 'enabled',
      title: '状态',
      nowrap: true,
      render: (row) => (
        <StatusTag tone={row.enabled ? 'success' : 'neutral'} size="sm">
          {row.enabled ? '启用' : '停用'}
        </StatusTag>
      ),
    },
    {
      key: 'actions',
      title: '操作',
      align: 'right',
      nowrap: true,
      render: (row) => (
        <div className="flex items-center justify-end gap-1.5">
          <Button
            size="sm"
            variant="ghost"
            onClick={(event) => {
              event.stopPropagation();
              onOpenVersions(row.skillKey);
            }}
          >
            版本
          </Button>
          <Button
            size="sm"
            variant="ghost"
            onClick={(event) => {
              event.stopPropagation();
              onToggleEnabled(row, !row.enabled);
            }}
          >
            {row.enabled ? '停用' : '启用'}
          </Button>
          <Button
            size="sm"
            variant="danger"
            onClick={(event) => {
              event.stopPropagation();
              onDelete(row);
            }}
          >
            删除
          </Button>
        </div>
      ),
    },
  ];

  return (
    <DataTable
      columns={columns}
      rows={rows}
      rowKey={(row) => row.skillKey}
      onRowClick={(row) => onOpenVersions(row.skillKey)}
      loading={loading}
      empty={empty}
      size="sm"
    />
  );
}
