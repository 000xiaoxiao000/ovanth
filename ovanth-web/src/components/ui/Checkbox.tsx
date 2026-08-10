import { forwardRef, type InputHTMLAttributes, type ReactNode } from 'react';
import { cn } from '@/lib/cn';

export type CheckboxProps = Omit<InputHTMLAttributes<HTMLInputElement>, 'type'> & {
  label?: ReactNode;
  wrapperClassName?: string;
};

export const Checkbox = forwardRef<HTMLInputElement, CheckboxProps>(function Checkbox(
  { label, className, wrapperClassName, disabled, ...rest },
  ref,
) {
  const control = (
    <input
      ref={ref}
      type="checkbox"
      disabled={disabled}
      className={cn(
        'h-4 w-4 shrink-0 cursor-pointer rounded-sm border border-line-strong accent-brand-600 transition',
        'focus:outline-none focus:shadow-focus',
        'disabled:cursor-not-allowed disabled:opacity-50',
        className,
      )}
      {...rest}
    />
  );

  if (!label) return control;

  return (
    <label
      className={cn(
        'inline-flex cursor-pointer select-none items-center gap-2 text-base text-ink-700',
        disabled && 'cursor-not-allowed opacity-60',
        wrapperClassName,
      )}
    >
      {control}
      <span>{label}</span>
    </label>
  );
});
