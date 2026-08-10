import { cn } from '@/lib/cn';
import { Button } from '@/components/ui/Button';
import { ChevronLeftIcon, ChevronRightIcon } from '@/components/ui/icons';

export type PaginationProps = {
  total: number;
  start: number;
  end: number;
  currentPage: number;
  pageCount: number;
  onPageChange: (page: number) => void;
  className?: string;
};

export function Pagination({
  total,
  start,
  end,
  currentPage,
  pageCount,
  onPageChange,
  className,
}: PaginationProps) {
  return (
    <div className={cn('flex items-center gap-2', className)}>
      <span className="whitespace-nowrap text-xs tabular-nums text-ink-500">
        {total ? `${start + 1}-${end} / ${total}` : '0 / 0'}
      </span>
      <Button
        variant="secondary"
        size="sm"
        disabled={currentPage <= 1}
        onClick={() => onPageChange(currentPage - 1)}
        icon={<ChevronLeftIcon size={13} />}
      >
        上一页
      </Button>
      <span className="whitespace-nowrap text-xs tabular-nums text-ink-500">
        {currentPage} / {pageCount}
      </span>
      <Button
        variant="secondary"
        size="sm"
        disabled={currentPage >= pageCount}
        onClick={() => onPageChange(currentPage + 1)}
      >
        下一页
        <ChevronRightIcon size={13} />
      </Button>
    </div>
  );
}
