import type { ReactNode } from 'react';
import { cn } from '@/lib/cn';
import { Input } from '@/components/ui/Input';
import { Select } from '@/components/ui/Select';
import { Pagination } from '@/components/ui/Pagination';
import { SearchIcon } from '@/components/ui/icons';

export type PageSizeOption = { value: number; label: string };

export type SearchBarProps = {
  value: string;
  onChange: (value: string) => void;
  placeholder: string;
  pageSize: number;
  onPageSizeChange: (size: number) => void;
  pageSizeOptions: PageSizeOption[];
  total: number;
  start: number;
  end: number;
  currentPage: number;
  pageCount: number;
  onPageChange: (page: number) => void;
  actions?: ReactNode;
  className?: string;
};

/** 组件化的列表控制条（等价原 renderListControls） */
export function SearchBar({
  value,
  onChange,
  placeholder,
  pageSize,
  onPageSizeChange,
  pageSizeOptions,
  total,
  start,
  end,
  currentPage,
  pageCount,
  onPageChange,
  actions,
  className,
}: SearchBarProps) {
  return (
    <div className={cn('flex flex-wrap items-center gap-2', className)}>
      <div className="min-w-[200px] flex-1">
        <Input
          value={value}
          onChange={(event) => onChange(event.target.value)}
          placeholder={placeholder}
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
  );
}
