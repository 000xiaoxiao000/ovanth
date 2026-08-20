import type { TaskDetail } from '@/api';
import { CodeBlock } from '@/components/ui/CodeBlock';
import { DescriptionList, type DescriptionItem } from '@/components/ui/DescriptionList';
import { EmptyState } from '@/components/ui/EmptyState';
import { InboxIcon } from '@/components/ui/icons';
import { TaskStatusBadge } from '@/components/business/TaskStatusBadge';
import { APPLICATION_OPTIONS, INTENT_OPTIONS } from '@/constants/options';
import { optionLabel, pretty } from '@/lib/format';

export type TaskDetailPanelProps = {
  detail: TaskDetail | null;
  emptyText?: string;
  /** 输入内容 / 补充信息代码块的最大高度（px），放大查看时可调大 */
  maxHeight?: number;
};

/** 任务详情展示：基础信息 + 输入内容 + 补充信息。 */
export function TaskDetailPanel({
  detail,
  emptyText = '选择一条记录查看',
  maxHeight = 360,
}: TaskDetailPanelProps) {
  if (!detail) {
    return <EmptyState icon={<InboxIcon size={20} />} title={emptyText} compact />;
  }

  const items: DescriptionItem[] = [
    {
      label: '记录编号',
      value: <code className="break-all font-mono text-sm">{detail.taskId}</code>,
    },
    { label: '状态', value: <TaskStatusBadge status={detail.status} /> },
    { label: '业务', value: optionLabel(APPLICATION_OPTIONS, detail.applicationId) },
    { label: '场景', value: optionLabel(INTENT_OPTIONS, detail.intent) },
    { label: '能力', value: detail.skillKey || '-' },
    { label: '版本', value: detail.skillVersion || '-' },
    {
      label: '会话编号',
      value: detail.sessionId ? (
        <code className="break-all font-mono text-sm">{detail.sessionId}</code>
      ) : (
        '-'
      ),
    },
    {
      label: '异常信息',
      value: detail.error ? <span className="text-danger">{detail.error}</span> : '-',
    },
  ];

  return (
    <div className="flex flex-col gap-4">
      <DescriptionList items={items} />

      <section>
        <h4 className="mb-2 text-sm font-medium text-ink-700">输入内容</h4>
        <CodeBlock content={pretty(detail.payload)} maxHeight={maxHeight} />
      </section>

      <section>
        <h4 className="mb-2 text-sm font-medium text-ink-700">补充信息</h4>
        <CodeBlock content={pretty(detail.context)} maxHeight={maxHeight} />
      </section>
    </div>
  );
}
