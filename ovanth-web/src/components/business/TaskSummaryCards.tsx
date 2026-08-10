import { StatCard } from '@/components/ui/StatCard';
import { ActivityIcon, AlertIcon, CheckCircleIcon, ListChecksIcon } from '@/components/ui/icons';
import type { TaskItem } from '@/api';

export type TaskSummary = {
  total: number;
  running: number;
  done: number;
  failed: number;
};

/** 统计口径与原实现完全一致。 */
export function buildTaskSummary(tasks: TaskItem[]): TaskSummary {
  return {
    total: tasks.length,
    running: tasks.filter((item) => item.status === 'RUNNING').length,
    done: tasks.filter((item) => item.status === 'DONE' || item.status === 'CONFIRMED').length,
    failed: tasks.filter((item) => item.status === 'FAILED' || item.status === 'REJECTED').length,
  };
}

export type TaskSummaryCardsProps = {
  summary: TaskSummary;
  /** 点击卡片按状态过滤，传空字符串表示全部 */
  onSelectStatus?: (status: string) => void;
};

export function TaskSummaryCards({ summary, onSelectStatus }: TaskSummaryCardsProps) {
  return (
    <div className="mb-4 grid grid-cols-2 gap-3 xl:grid-cols-4">
      <StatCard
        label="任务总数"
        value={summary.total}
        hint="当前列表中的记录"
        tone="neutral"
        icon={<ListChecksIcon size={16} />}
        onClick={onSelectStatus ? () => onSelectStatus('') : undefined}
      />
      <StatCard
        label="处理中"
        value={summary.running}
        hint="正在执行的记录"
        tone="info"
        icon={<ActivityIcon size={16} />}
        onClick={onSelectStatus ? () => onSelectStatus('RUNNING') : undefined}
      />
      <StatCard
        label="已完成"
        value={summary.done}
        hint="已经结束的记录"
        tone="success"
        icon={<CheckCircleIcon size={16} />}
        onClick={onSelectStatus ? () => onSelectStatus('DONE') : undefined}
      />
      <StatCard
        label="异常"
        value={summary.failed}
        hint="需要关注的记录"
        tone="danger"
        icon={<AlertIcon size={16} />}
        onClick={onSelectStatus ? () => onSelectStatus('FAILED') : undefined}
      />
    </div>
  );
}
