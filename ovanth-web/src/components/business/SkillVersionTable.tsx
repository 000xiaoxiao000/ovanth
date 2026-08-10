import type { CapabilityVersionSummary } from '@/api';
import { Chip } from '@/components/ui/Chip';
import { DataTable, type Column } from '@/components/ui/DataTable';
import { IconButton } from '@/components/ui/IconButton';
import { StatusTag } from '@/components/ui/StatusTag';
import { ArchiveIcon, CheckIcon, EditIcon } from '@/components/ui/icons';
import { formatTime } from '@/lib/format';

export type SkillVersionTableProps = {
  rows: CapabilityVersionSummary[];
  loading?: boolean;
  /** 正在编辑的版本，格式 `${skillKey}@${version}`，命中的行高亮 */
  editingKey: string;
  skillKey: string;
  onEdit: (item: CapabilityVersionSummary) => void;
  onPublish: (skillKey: string, version: string) => void;
  /** 归档版本（新模型版本不可物理删除） */
  onArchive: (item: CapabilityVersionSummary) => void;
  empty?: string;
};

/** 版本历史：编辑 / 设为当前 / 归档，状态列展示 DRAFT/PUBLISHED/ARCHIVED。 */
export function SkillVersionTable({
  rows,
  loading = false,
  editingKey,
  skillKey,
  onEdit,
  onPublish,
  onArchive,
  empty = '点击一个能力查看版本',
}: SkillVersionTableProps) {
  const statusTone = (status: string): 'success' | 'warning' | 'neutral' => {
    if (status === 'PUBLISHED') return 'success';
    if (status === 'ARCHIVED') return 'neutral';
    return 'warning';
  };

  const columns: Column<CapabilityVersionSummary>[] = [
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
      key: 'status',
      title: '状态',
      nowrap: true,
      render: (row) => (
        <StatusTag tone={statusTone(row.status)} size="sm">
          {row.status}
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
      key: 'instruction',
      title: '处理要求',
      render: (row) => (
        <span className="line-clamp-2 text-ink-500">{row.instruction || '-'}</span>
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
            icon={<EditIcon size={14} />}
            label="编辑版本"
            variant="ghost"
            onClick={(event) => {
              event.stopPropagation();
              onEdit(row);
            }}
          />
          {row.status !== 'ARCHIVED' && !row.current ? (
            <IconButton
              size="sm"
              icon={<CheckIcon size={14} />}
              label="设为当前"
              variant="ghost"
              className="text-success hover:bg-success-soft hover:text-success"
              onClick={(event) => {
                event.stopPropagation();
                onPublish(skillKey, row.version);
              }}
            />
          ) : null}
          {row.status !== 'ARCHIVED' ? (
            <IconButton
              size="sm"
              icon={<ArchiveIcon size={14} />}
              label="归档版本"
              variant="ghost"
              className="text-danger hover:bg-danger-soft hover:text-danger"
              onClick={(event) => {
                event.stopPropagation();
                onArchive(row);
              }}
            />
          ) : null}
        </div>
      ),
    },
  ];

  return (
    <DataTable
      columns={columns}
      rows={rows}
      rowKey={(row) => `${skillKey}@${row.version}`}
      selectedKey={editingKey}
      onRowClick={(row) => onEdit(row)}
      loading={loading}
      empty={empty}
      size="sm"
      stickyHeader
      maxHeight={360}
    />
  );
}
