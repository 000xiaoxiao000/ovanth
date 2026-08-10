import type { CapabilitySummary } from '@/api';
import { Chip } from '@/components/ui/Chip';
import { DataTable, type Column } from '@/components/ui/DataTable';
import { IconButton } from '@/components/ui/IconButton';
import { StatusTag } from '@/components/ui/StatusTag';
import { LayersIcon, PowerIcon, TrashIcon } from '@/components/ui/icons';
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
          {/* currentVersion 后端已带 v 前缀（如 "v2"），不要重复拼接 */}
          {row.currentVersion ? <Chip>当前 {row.currentVersion}</Chip> : null}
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
          <IconButton
            size="sm"
            icon={<LayersIcon size={14} />}
            label="查看版本"
            variant="ghost"
            onClick={(event) => {
              event.stopPropagation();
              onOpenVersions(row.skillKey);
            }}
          />
          <IconButton
            size="sm"
            icon={<PowerIcon size={14} />}
            label={row.enabled ? '停用能力' : '启用能力'}
            variant="ghost"
            onClick={(event) => {
              event.stopPropagation();
              onToggleEnabled(row, !row.enabled);
            }}
          />
          <IconButton
            size="sm"
            icon={<TrashIcon size={14} />}
            label="删除能力"
            variant="ghost"
            className="text-danger hover:bg-danger-soft hover:text-danger"
            onClick={(event) => {
              event.stopPropagation();
              onDelete(row);
            }}
          />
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
      stickyHeader
      maxHeight={430}
    />
  );
}
