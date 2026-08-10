import { forwardRef, type SelectHTMLAttributes } from 'react';
import { cn } from '@/lib/cn';
import { ChevronDownIcon } from '@/components/ui/icons';

export type SelectProps = SelectHTMLAttributes<HTMLSelectElement> & {
  invalid?: boolean;
  wrapperClassName?: string;
};

export const Select = forwardRef<HTMLSelectElement, SelectProps>(function Select(
  { invalid = false, className, wrapperClassName, children, ...rest },
  ref,
) {
  return (
    <div className={cn('relative w-full', wrapperClassName)}>
      <select
        ref={ref}
        className={cn(
          'h-9 w-full appearance-none rounded border bg-surface pl-3 pr-8 text-base text-ink-900 transition',
          'focus:outline-none focus:shadow-focus',
          'disabled:cursor-not-allowed disabled:bg-subtle disabled:text-ink-400',
          invalid ? 'border-danger focus:border-danger' : 'border-line focus:border-brand-500',
          className,
        )}
        {...rest}
      >
        {children}
      </select>
      <span className="pointer-events-none absolute right-2.5 top-1/2 -translate-y-1/2 text-ink-400">
        <ChevronDownIcon size={14} />
      </span>
    </div>
  );
});
