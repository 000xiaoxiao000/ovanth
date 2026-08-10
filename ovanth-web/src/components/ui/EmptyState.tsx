import type { ReactNode } from 'react';
import { cn } from '@/lib/cn';
import { InboxIcon } from '@/components/ui/icons';

export type EmptyStateProps = {
  title: ReactNode;
  description?: ReactNode;
  icon?: ReactNode;
  action?: ReactNode;
  compact?: boolean;
  className?: string;
};

export function EmptyState({
  title,
  description,
  icon,
  action,
  compact = false,
  className,
}: EmptyStateProps) {
  return (
    <div
      className={cn(
        'flex flex-col items-center justify-center gap-2 text-center',
        compact ? 'py-6' : 'py-10',
        className,
      )}
    >
      <span className="inline-flex h-9 w-9 items-center justify-center rounded-full bg-muted text-ink-400">
        {icon ?? <InboxIcon size={18} />}
      </span>
      <p className="text-base text-ink-500">{title}</p>
      {description ? <p className="text-xs text-ink-400">{description}</p> : null}
      {action ? <div className="mt-2">{action}</div> : null}
    </div>
  );
}
