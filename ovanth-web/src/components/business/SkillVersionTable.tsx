import type { SkillItem } from '@/api';
import { Button } from '@/components/ui/Button';
import { Chip } from '@/components/ui/Chip';
import { DataTable, type Column } from '@/components/ui/DataTable';
import { StatusTag } from '@/components/ui/StatusTag';
import { formatTime } from '@/lib/format';

export type SkillVersionTableProps = {
  rows: SkillItem[];
  loading?: boolean;
  /** 正在编辑的版本，格式 `${skillKey}@${version}`，命中的行高亮 */
  editingKey: string;
  onEdit: (item: SkillItem) => void;
  onToggleEnabled: (item: SkillItem, enabled: boolean) => void;
  onPublish: (skillKey: string, version: string) => void;
  onDelete: (item: SkillItem) => void;
  empty?: string;
};

/** 版本历史：编辑 / 启用停用 / 设为当前 / 删除，四个行操作与原实现一致。 */
export function SkillVersionTable({
  rows,
  loading = false,
  editingKey,
  onEdit,
  onToggleEnabled,
  onPublish,
  onDelete,
  empty = '点击一个能力查看版本',
}: SkillVersionTableProps) {
  const columns: Column<SkillItem>[] = [
    {
      key: 'version',
      title: '版本',
      nowrap: true,
      render: (row) => (
        <div className="flex items-center gap-1.5">
          <code className="font-mono text-sm text-ink-900">{row.version}</code>
          {row.current ? <Chip>当前</Chip> : null}
        </div>
      ),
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
      key: 'publishedAt',
      title: '发布时间',
      nowrap: true,
      render: (row) => formatTime(row.publishedAt),
    },
    {
      key: 'description',
      title: '说明',
      render: (row) => <span className="text-ink-500">{row.description || '-'}</span>,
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
              onEdit(row);
            }}
          >
            编辑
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
            variant="success"
            onClick={(event) => {
              event.stopPropagation();
              onPublish(row.skillKey, row.version);
            }}
          >
            设为当前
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
      // 与 editingKey 同格式，便于 DataTable 直接命中高亮
      rowKey={(row) => `${row.skillKey}@${row.version}`}
      selectedKey={editingKey}
      onRowClick={(row) => onEdit(row)}
      loading={loading}
      empty={empty}
      size="sm"
    />
  );
}
