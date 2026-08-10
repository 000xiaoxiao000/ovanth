import type { ReactNode } from 'react';
import { cn } from '@/lib/cn';
import { EmptyState } from '@/components/ui/EmptyState';
import { Spinner } from '@/components/ui/Spinner';

export type Column<T> = {
  key: string;
  title: ReactNode;
  width?: number | string;
  align?: 'left' | 'right' | 'center';
  nowrap?: boolean;
  render: (row: T, index: number) => ReactNode;
};

export type DataTableProps<T> = {
  columns: Column<T>[];
  rows: T[];
  rowKey: (row: T) => string;
  selectedKey?: string;
  onRowClick?: (row: T) => void;
  loading?: boolean;
  empty?: ReactNode;
  size?: 'sm' | 'md';
  stickyHeader?: boolean;
  maxHeight?: number;
  className?: string;
};

const ALIGN_CLASS = {
  left: 'text-left',
  right: 'text-right',
  center: 'text-center',
};

export function DataTable<T>({
  columns,
  rows,
  rowKey,
  selectedKey,
  onRowClick,
  loading = false,
  empty,
  size = 'md',
  stickyHeader = false,
  maxHeight,
  className,
}: DataTableProps<T>) {
  const cellPad = size === 'sm' ? 'px-3 py-2' : 'px-3.5 py-2.5';

  return (
    <div
      className={cn('overflow-auto rounded border border-line', className)}
      style={maxHeight ? { maxHeight } : undefined}
    >
      <table className="w-full border-collapse text-base">
        <thead className={cn('bg-subtle', stickyHeader && 'sticky top-0 z-10')}>
          <tr>
            {columns.map((column) => (
              <th
                key={column.key}
                scope="col"
                style={column.width ? { width: column.width } : undefined}
                className={cn(
                  'border-b border-line text-xs font-medium text-ink-500',
                  cellPad,
                  ALIGN_CLASS[column.align ?? 'left'],
                  column.nowrap && 'whitespace-nowrap',
                )}
              >
                {column.title}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {loading && !rows.length ? (
            <tr>
              <td colSpan={columns.length} className="px-3.5 py-10">
                <div className="flex items-center justify-center gap-2 text-ink-400">
                  <Spinner size={16} />
                  <span className="text-base">加载中…</span>
                </div>
              </td>
            </tr>
          ) : null}

          {!loading && !rows.length ? (
            <tr>
              <td colSpan={columns.length} className="p-0">
                {typeof empty === 'string' || empty === undefined ? (
                  <EmptyState title={empty ?? '暂无数据'} compact />
                ) : (
                  empty
                )}
              </td>
            </tr>
          ) : null}

          {rows.map((row, index) => {
            const key = rowKey(row);
            const selected = !!selectedKey && selectedKey === key;
            return (
              <tr
                key={key}
                onClick={onRowClick ? () => onRowClick(row) : undefined}
                className={cn(
                  'border-b border-line-soft transition last:border-b-0',
                  onRowClick && 'cursor-pointer',
                  selected ? 'bg-brand-50' : 'hover:bg-subtle',
                )}
              >
                {columns.map((column) => (
                  <td
                    key={column.key}
                    className={cn(
                      'align-middle text-ink-700',
                      cellPad,
                      ALIGN_CLASS[column.align ?? 'left'],
                      column.nowrap && 'whitespace-nowrap',
                    )}
                  >
                    {column.render(row, index)}
                  </td>
                ))}
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
