import { StatCard } from '@/components/ui/StatCard';
import { ActivityIcon, CheckCircleIcon, CloseIcon, ListChecksIcon } from '@/components/ui/icons';
import type { TaskItem } from '@/api';

export type TaskSummary = {
  total: number;
  running: number;
  confirmed: number;
  rejected: number;
};

/** 统计口径与后端 AiDraftStatus 真实枚举对齐（PENDING/RUNNING/DONE/FAILED/CONFIRMED/REJECTED）。 */
export function buildTaskSummary(tasks: TaskItem[]): TaskSummary {
  return {
    total: tasks.length,
    running: tasks.filter((item) => item.status === 'RUNNING' || item.status === 'PENDING').length,
    confirmed: tasks.filter((item) => item.status === 'CONFIRMED').length,
    rejected: tasks.filter((item) => item.status === 'REJECTED').length,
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
        label="已通过"
        value={summary.confirmed}
        hint="人工确认通过"
        tone="success"
        icon={<CheckCircleIcon size={16} />}
        onClick={onSelectStatus ? () => onSelectStatus('CONFIRMED') : undefined}
      />
      <StatCard
        label="已驳回"
        value={summary.rejected}
        hint="需要重新提交"
        tone="danger"
        icon={<CloseIcon size={16} />}
        onClick={onSelectStatus ? () => onSelectStatus('REJECTED') : undefined}
      />
    </div>
  );
}
