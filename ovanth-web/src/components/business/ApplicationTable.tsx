import { Button } from '@/components/ui/Button';
import { DataTable, type Column } from '@/components/ui/DataTable';
import { StatusTag } from '@/components/ui/StatusTag';
import { formatTime } from '@/lib/format';
import type { ApplicationSummary } from '@/services/applicationService';

export type ApplicationTableProps = {
  rows: ApplicationSummary[];
  loading?: boolean;
  empty?: string;
  /** 点击某行业务线，联动打开详情抽屉。 */
  onRowClick?: (row: ApplicationSummary) => void;
  /** 停用某业务线。 */
  onDeactivate?: (row: ApplicationSummary) => void;
};

/** 业务线列表表格。 */
export function ApplicationTable({
  rows,
  loading = false,
  empty = '当前空间尚未接入任何业务线',
  onRowClick,
  onDeactivate,
}: ApplicationTableProps) {
  const columns: Column<ApplicationSummary>[] = [
    {
      key: 'applicationId',
      title: '业务线 ID',
      nowrap: true,
      render: (row) => (
        <span className="font-mono text-sm text-ink-700">{row.applicationId}</span>
      ),
    },
    {
      key: 'name',
      title: '名称',
      nowrap: true,
      render: (row) => <span className="font-medium text-ink-900">{row.name}</span>,
    },
    {
      key: 'owner',
      title: '负责人',
      nowrap: true,
      render: (row) => <span className="text-ink-500">{row.owner || '-'}</span>,
    },
    {
      key: 'status',
      title: '状态',
      nowrap: true,
      render: (row) => (
        <StatusTag tone={row.status === 'ACTIVE' ? 'success' : 'neutral'} size="sm" dot>
          {row.status === 'ACTIVE' ? '启用' : '停用'}
        </StatusTag>
      ),
    },
    {
      key: 'total',
      title: '调用次数',
      align: 'right',
      nowrap: true,
      render: (row) => <span className="tabular-nums">{row.total}</span>,
    },
    {
      key: 'success',
      title: '成功',
      align: 'right',
      nowrap: true,
      render: (row) => <span className="tabular-nums text-success">{row.success}</span>,
    },
    {
      key: 'failed',
      title: '失败',
      align: 'right',
      nowrap: true,
      render: (row) => (
        <span className={row.failed > 0 ? 'tabular-nums text-danger' : 'tabular-nums text-ink-400'}>
          {row.failed}
        </span>
      ),
    },
    {
      key: 'lastActive',
      title: '最近活跃',
      nowrap: true,
      render: (row) => (
        <span className="text-sm text-ink-400">{row.lastActive ? formatTime(row.lastActive) : '-'}</span>
      ),
    },
    {
      key: 'actions',
      title: '操作',
      align: 'right',
      nowrap: true,
      render: (row) =>
        row.status === 'ACTIVE' && onDeactivate ? (
          <Button variant="ghost" size="sm" onClick={() => onDeactivate(row)}>
            停用
          </Button>
        ) : null,
    },
  ];

  return (
    <DataTable
      columns={columns}
      rows={rows}
      rowKey={(row) => row.applicationId}
      loading={loading}
      empty={empty}
      size="sm"
      onRowClick={onRowClick}
    />
  );
}
