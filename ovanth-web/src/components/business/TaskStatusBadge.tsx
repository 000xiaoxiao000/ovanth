import { StatusTag, type Tone } from '@/components/ui/StatusTag';
import { TASK_STATUS_OPTIONS } from '@/constants/options';
import { optionLabel } from '@/lib/format';

export type TaskStatusBadgeProps = {
  status: string;
  size?: 'sm' | 'md';
};

const STATUS_TONE: Record<string, Tone> = {
  PENDING: 'neutral',
  RUNNING: 'info',
  DONE: 'success',
  CONFIRMED: 'success',
  FAILED: 'danger',
  REJECTED: 'danger',
};

/** 任务状态徽标，文案沿用原实现的中文映射。 */
export function TaskStatusBadge({ status, size = 'sm' }: TaskStatusBadgeProps) {
  return (
    <StatusTag tone={STATUS_TONE[status] ?? 'neutral'} size={size} dot>
      {optionLabel(TASK_STATUS_OPTIONS, status)}
    </StatusTag>
  );
}
