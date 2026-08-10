import type { ReactNode } from 'react';
import { cn } from '@/lib/cn';

export type TabItem = {
  value: string;
  label: ReactNode;
  /** 显示在 label 旁的次要数字（如「启用 12」），可选 */
  count?: number;
};

export type TabsProps = {
  value: string;
  onChange: (value: string) => void;
  items: TabItem[];
  className?: string;
  size?: 'sm' | 'md';
};

/**
 * 简单的 tab 切换控件，纯受控。
 * 用在能力列表 / 文件列表等「操作相同、只是按状态过滤」的场景，
 * 让用户不用逐行滚动直接跳到目标子集。
 */
export function Tabs({ value, onChange, items, className, size = 'md' }: TabsProps) {
  const pad = size === 'sm' ? 'px-2.5 py-1 text-sm' : 'px-3 py-1.5 text-sm';
  return (
    <div
      role="tablist"
      className={cn(
        'inline-flex shrink-0 items-center gap-1 rounded-md border border-line bg-surface p-1',
        className,
      )}
    >
      {items.map((item) => {
        const active = item.value === value;
        return (
          <button
            key={item.value}
            type="button"
            role="tab"
            aria-selected={active}
            onClick={() => onChange(item.value)}
            className={cn(
              'inline-flex items-center gap-1 rounded font-medium transition',
              pad,
              active
                ? 'bg-brand-500 text-white shadow-sm'
                : 'text-ink-600 hover:bg-subtle hover:text-ink-900',
            )}
          >
            <span>{item.label}</span>
            {typeof item.count === 'number' ? (
              <span
                className={cn(
                  'inline-flex h-5 min-w-[20px] items-center justify-center rounded px-1 text-2xs',
                  active ? 'bg-white/20 text-white' : 'bg-subtle text-ink-500',
                )}
              >
                {item.count}
              </span>
            ) : null}
          </button>
        );
      })}
    </div>
  );
}
