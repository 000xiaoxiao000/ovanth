import type { BindingItem } from '@/api';
import { Chip } from '@/components/ui/Chip';
import { DataTable, type Column } from '@/components/ui/DataTable';
import { StatusTag } from '@/components/ui/StatusTag';
import { APPLICATION_OPTIONS, INTENT_OPTIONS } from '@/constants/options';
import { optionLabel } from '@/lib/format';

export type BindingTableProps = {
  rows: BindingItem[];
  loading?: boolean;
  empty?: string;
};

/** 当前接入：业务 / 场景 / 能力 / 状态 / 说明。 */
export function BindingTable({
  rows,
  loading = false,
  empty = '当前业务还没有接入能力',
}: BindingTableProps) {
  const columns: Column<BindingItem>[] = [
    {
      key: 'applicationId',
      title: '业务',
      nowrap: true,
      render: (row) => optionLabel(APPLICATION_OPTIONS, row.applicationId),
    },
    {
      key: 'intent',
      title: '场景',
      nowrap: true,
      render: (row) => optionLabel(INTENT_OPTIONS, row.intent),
    },
    {
      key: 'skillKey',
      title: '能力',
      render: (row) => (
        <div className="flex min-w-0 items-center gap-1.5">
          <code className="truncate font-mono text-sm text-ink-900">{row.skillKey}</code>
          {row.priority !== undefined && row.priority <= 10 ? <Chip>兜底</Chip> : null}
        </div>
      ),
    },
    {
      key: 'priority',
      title: '优先级',
      nowrap: true,
      render: (row) => row.priority ?? 100,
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
      key: 'bindConfig',
      title: '说明',
      render: (row) => <span className="text-ink-500">{row.bindConfig || '-'}</span>,
    },
  ];

  return (
    <DataTable
      columns={columns}
      rows={rows}
      rowKey={(row) => `${row.applicationId}-${row.intent || 'default'}-${row.skillKey}`}
      loading={loading}
      empty={empty}
      size="sm"
    />
  );
}
