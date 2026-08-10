import type { ReactNode } from 'react';
import { cn } from '@/lib/cn';

export type ChipProps = {
  children: ReactNode;
  className?: string;
};

/** 小标签（原 .chip），用于「当前」「默认」等轻量标注 */
export function Chip({ children, className }: ChipProps) {
  return (
    <span
      className={cn(
        'ml-1.5 inline-flex items-center rounded-full bg-brand-50 px-1.5 py-0.5 text-2xs font-medium text-brand-700 ring-1 ring-inset ring-brand-200',
        className,
      )}
    >
      {children}
    </span>
  );
}
