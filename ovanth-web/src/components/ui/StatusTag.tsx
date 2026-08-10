import type { ReactNode } from 'react';
import { cn } from '@/lib/cn';

export type Tone = 'neutral' | 'info' | 'success' | 'warning' | 'danger';

export type StatusTagProps = {
  tone?: Tone;
  children: ReactNode;
  size?: 'sm' | 'md';
  dot?: boolean;
  className?: string;
};

const TONE_CLASS: Record<Tone, string> = {
  neutral: 'bg-muted text-ink-500 ring-line',
  info: 'bg-info-soft text-info ring-info-ring',
  success: 'bg-success-soft text-success ring-success-ring',
  warning: 'bg-warning-soft text-warning ring-warning-ring',
  danger: 'bg-danger-soft text-danger ring-danger-ring',
};

const DOT_CLASS: Record<Tone, string> = {
  neutral: 'bg-ink-400',
  info: 'bg-info',
  success: 'bg-success',
  warning: 'bg-warning',
  danger: 'bg-danger',
};

export function StatusTag({
  tone = 'neutral',
  children,
  size = 'sm',
  dot = false,
  className,
}: StatusTagProps) {
  return (
    <span
      className={cn(
        'inline-flex items-center gap-1 whitespace-nowrap rounded-full font-medium ring-1 ring-inset',
        size === 'sm' ? 'px-2 py-0.5 text-2xs' : 'px-2.5 py-1 text-xs',
        TONE_CLASS[tone],
        className,
      )}
    >
      {dot ? <span className={cn('h-1.5 w-1.5 rounded-full', DOT_CLASS[tone])} /> : null}
      {children}
    </span>
  );
}
