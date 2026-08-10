import type { ReactNode } from 'react';
import { Input } from '@/components/ui/Input';
import { Pagination } from '@/components/ui/Pagination';
import { SearchIcon } from '@/components/ui/icons';
import { Select } from '@/components/ui/Select';
import { Tabs, type TabItem } from '@/components/ui/Tabs';
import { cn } from '@/lib/cn';

export type ListFilterBarProps = {
  search: string;
  onSearchChange: (value: string) => void;
  searchPlaceholder: string;
  pageSize: number;
  onPageSizeChange: (size: number) => void;
  pageSizeOptions: { value: number; label: string }[];
  /** tab 切换（如「全部 / 已启用 / 已停用」），可选；不传就不渲染 tab */
  tabs?: TabItem[];
  activeTab?: string;
  onTabChange?: (value: string) => void;
  total: number;
  start: number;
  end: number;
  currentPage: number;
  pageCount: number;
  onPageChange: (page: number) => void;
  className?: string;
  /** 额外操作（如「新增」「导入」），右侧显示 */
  actions?: ReactNode;
};

/**
 * 列表筛选工具条：在原来 SearchBar 的基础上增加 tab 切换与右侧自定义操作，
 * 让用户不必逐项滚动就能聚焦于自己关心的子集。
 */
export function ListFilterBar({
  search,
  onSearchChange,
  searchPlaceholder,
  pageSize,
  onPageSizeChange,
  pageSizeOptions,
  tabs,
  activeTab,
  onTabChange,
  total,
  start,
  end,
  currentPage,
  pageCount,
  onPageChange,
  className,
  actions,
}: ListFilterBarProps) {
  return (
    <div className={cn('flex flex-col gap-2', className)}>
      {tabs && tabs.length > 0 && onTabChange && activeTab !== undefined ? (
        <div className="flex flex-wrap items-center justify-between gap-2">
          <Tabs value={activeTab} onChange={onTabChange} items={tabs} size="sm" />
          <span className="text-xs text-ink-400">
            共 {total} 项
          </span>
        </div>
      ) : null}

      <div className="flex flex-wrap items-center gap-2">
        <div className="min-w-[200px] flex-1">
          <Input
            value={search}
            onChange={(event) => onSearchChange(event.target.value)}
            placeholder={searchPlaceholder}
            prefixIcon={<SearchIcon size={14} />}
          />
        </div>

        <Select
          value={pageSize}
          onChange={(event) => onPageSizeChange(Number(event.target.value))}
          wrapperClassName="w-[118px] shrink-0"
        >
          {pageSizeOptions.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </Select>

        {actions ? <div className="flex shrink-0 items-center gap-2">{actions}</div> : null}

        <Pagination
          className="shrink-0"
          total={total}
          start={start}
          end={end}
          currentPage={currentPage}
          pageCount={pageCount}
          onPageChange={onPageChange}
        />
      </div>
    </div>
  );
}
