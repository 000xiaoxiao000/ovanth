import { forwardRef, type InputHTMLAttributes, type ReactNode } from 'react';
import { cn } from '@/lib/cn';

export type InputProps = InputHTMLAttributes<HTMLInputElement> & {
  prefixIcon?: ReactNode;
  invalid?: boolean;
  wrapperClassName?: string;
};

export const Input = forwardRef<HTMLInputElement, InputProps>(function Input(
  { prefixIcon, invalid = false, className, wrapperClassName, ...rest },
  ref,
) {
  const control = (
    <input
      ref={ref}
      className={cn(
        'h-9 w-full rounded border bg-surface px-3 text-base text-ink-900 transition',
        'placeholder:text-ink-400',
        'focus:outline-none focus:shadow-focus',
        'disabled:cursor-not-allowed disabled:bg-subtle disabled:text-ink-400',
        invalid ? 'border-danger focus:border-danger' : 'border-line focus:border-brand-500',
        prefixIcon && 'pl-8',
        className,
      )}
      {...rest}
    />
  );

  if (!prefixIcon) {
    return control;
  }

  return (
    <div className={cn('relative w-full', wrapperClassName)}>
      <span className="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-ink-400">
        {prefixIcon}
      </span>
      {control}
    </div>
  );
});
