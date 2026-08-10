import type { TaskItem } from '@/api';
import { Button } from '@/components/ui/Button';
import { DataTable, type Column } from '@/components/ui/DataTable';
import { TaskStatusBadge } from '@/components/business/TaskStatusBadge';
import { APPLICATION_OPTIONS, INTENT_OPTIONS } from '@/constants/options';
import { optionLabel } from '@/lib/format';

export type TaskTableProps = {
  rows: TaskItem[];
  loading?: boolean;
  selectedTaskId?: string;
  onView: (taskId: string) => void;
  onConfirm: (taskId: string, confirmed: boolean) => void;
  empty?: string;
};

/** 任务列表表格，列与操作与原实现一一对应。 */
export function TaskTable({
  rows,
  loading = false,
  selectedTaskId,
  onView,
  onConfirm,
  empty = '暂无记录',
}: TaskTableProps) {
  const columns: Column<TaskItem>[] = [
    {
      key: 'taskId',
      title: '记录编号',
      width: 190,
      render: (row) => (
        <code className="block truncate font-mono text-sm text-ink-900" title={row.taskId}>
          {row.taskId}
        </code>
      ),
    },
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
      nowrap: true,
      render: (row) => row.skillKey || '-',
    },
    {
      key: 'skillVersion',
      title: '版本',
      nowrap: true,
      render: (row) => row.skillVersion || '-',
    },
    {
      key: 'status',
      title: '状态',
      nowrap: true,
      render: (row) => <TaskStatusBadge status={row.status} />,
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
              onView(row.taskId);
            }}
          >
            查看
          </Button>
          {row.status === 'DONE' ? (
            <>
              <Button
                size="sm"
                variant="success"
                onClick={(event) => {
                  event.stopPropagation();
                  onConfirm(row.taskId, true);
                }}
              >
                通过
              </Button>
              <Button
                size="sm"
                variant="danger"
                onClick={(event) => {
                  event.stopPropagation();
                  onConfirm(row.taskId, false);
                }}
              >
                驳回
              </Button>
            </>
          ) : null}
        </div>
      ),
    },
  ];

  return (
    <DataTable
      columns={columns}
      rows={rows}
      rowKey={(row) => row.taskId}
      selectedKey={selectedTaskId}
      onRowClick={(row) => onView(row.taskId)}
      loading={loading}
      empty={empty}
      size="sm"
    />
  );
}
