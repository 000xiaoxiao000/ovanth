import type { TaskItem } from '@/api';
import { Button } from '@/components/ui/Button';
import { DataTable, type Column } from '@/components/ui/DataTable';
import { TaskStatusBadge } from '@/components/business/TaskStatusBadge';
import { INTENT_OPTIONS } from '@/constants/options';
import { formatTime, optionLabel } from '@/lib/format';

export type SessionTaskTableProps = {
  rows: TaskItem[];
  loading?: boolean;
  onView: (taskId: string) => void;
  empty?: string;
};

/** 会话历史表格，列与原实现一致。 */
export function SessionTaskTable({
  rows,
  loading = false,
  onView,
  empty = '该会话暂无记录',
}: SessionTaskTableProps) {
  const columns: Column<TaskItem>[] = [
    {
      key: 'taskId',
      title: '记录编号',
      width: 200,
      render: (row) => (
        <code className="block truncate font-mono text-sm text-ink-900" title={row.taskId}>
          {row.taskId}
        </code>
      ),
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
      nowrap: true,
      render: (row) => row.skillKey || '-',
    },
    {
      key: 'status',
      title: '状态',
      nowrap: true,
      render: (row) => <TaskStatusBadge status={row.status} />,
    },
    {
      key: 'createdAt',
      title: '创建时间',
      nowrap: true,
      render: (row) => formatTime(row.createdAt),
    },
    {
      key: 'actions',
      title: '操作',
      align: 'right',
      nowrap: true,
      render: (row) => (
        <Button
          size="sm"
          variant="ghost"
          onClick={(event) => {
            event.stopPropagation();
            onView(row.taskId);
          }}
        >
          查看
        </Button>
      ),
    },
  ];

  return (
    <DataTable
      columns={columns}
      rows={rows}
      rowKey={(row) => row.taskId}
      onRowClick={(row) => onView(row.taskId)}
      loading={loading}
      empty={empty}
      size="sm"
    />
  );
}
