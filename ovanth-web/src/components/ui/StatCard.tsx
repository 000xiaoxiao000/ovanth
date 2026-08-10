import type { ReactNode } from 'react';
import { cn } from '@/lib/cn';

export type StatTone = 'neutral' | 'info' | 'success' | 'danger';

export type StatCardProps = {
  label: string;
  value: ReactNode;
  hint?: string;
  tone?: StatTone;
  icon?: ReactNode;
  onClick?: () => void;
};

const TONE_ICON_CLASS: Record<StatTone, string> = {
  neutral: 'bg-muted text-ink-500',
  info: 'bg-info-soft text-info',
  success: 'bg-success-soft text-success',
  danger: 'bg-danger-soft text-danger',
};

const TONE_VALUE_CLASS: Record<StatTone, string> = {
  neutral: 'text-ink-900',
  info: 'text-ink-900',
  success: 'text-ink-900',
  danger: 'text-danger',
};

export function StatCard({
  label,
  value,
  hint,
  tone = 'neutral',
  icon,
  onClick,
}: StatCardProps) {
  const interactive = typeof onClick === 'function';
  return (
    <div
      role={interactive ? 'button' : undefined}
      tabIndex={interactive ? 0 : undefined}
      onClick={onClick}
      onKeyDown={
        interactive
          ? (event) => {
              if (event.key === 'Enter' || event.key === ' ') {
                event.preventDefault();
                onClick?.();
              }
            }
          : undefined
      }
      className={cn(
        'rounded-lg border border-line bg-surface p-4 shadow-card transition md:p-5',
        interactive && 'cursor-pointer hover:border-line-strong hover:shadow-pop',
        interactive && 'focus:outline-none focus:shadow-focus',
      )}
    >
      <div className="flex items-start justify-between gap-3">
        <span className="text-sm text-ink-500">{label}</span>
        {icon ? (
          <span
            className={cn(
              'inline-flex h-7 w-7 items-center justify-center rounded-md',
              TONE_ICON_CLASS[tone],
            )}
          >
            {icon}
          </span>
        ) : null}
      </div>
      <div className={cn('mt-2 text-3xl font-semibold tracking-tight', TONE_VALUE_CLASS[tone])}>
        {value}
      </div>
      {hint ? <div className="mt-1 text-xs text-ink-400">{hint}</div> : null}
    </div>
  );
}
