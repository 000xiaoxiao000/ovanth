import type { ReactNode } from 'react';
import { cn } from '@/lib/cn';

export type DescriptionItem = {
  label: string;
  value: ReactNode;
  /** 该项是否独占整行 */
  span?: boolean;
};

export type DescriptionListProps = {
  items: DescriptionItem[];
  /** 每行的列数，默认 1 列（label 左、value 右） */
  columns?: 1 | 2;
  className?: string;
};

/**
 * 键值对信息展示，等价原实现中的 .kv 网格。
 */
export function DescriptionList({ items, columns = 1, className }: DescriptionListProps) {
  return (
    <dl
      className={cn(
        'grid gap-x-6',
        columns === 2 ? 'grid-cols-1 md:grid-cols-2' : 'grid-cols-1',
        className,
      )}
    >
      {items.map((item) => (
        <div
          key={item.label}
          className={cn(
            'flex items-start gap-3 border-b border-line-soft py-2 last:border-b-0',
            item.span && columns === 2 && 'md:col-span-2',
          )}
        >
          <dt className="w-[92px] shrink-0 truncate text-sm text-ink-500">{item.label}</dt>
          <dd className="min-w-0 flex-1 break-words text-base text-ink-900">{item.value}</dd>
        </div>
      ))}
    </dl>
  );
}
