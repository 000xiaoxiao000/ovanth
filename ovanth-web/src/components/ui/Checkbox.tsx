import { forwardRef, useEffect, useRef, type InputHTMLAttributes, type ReactNode } from 'react';
import { cn } from '@/lib/cn';

export type CheckboxProps = Omit<InputHTMLAttributes<HTMLInputElement>, 'type'> & {
  label?: ReactNode;
  wrapperClassName?: string;
  /** 原生 indeterminate 状态（半选）。需通过 ref 同步到 DOM。 */
  indeterminate?: boolean;
};

export const Checkbox = forwardRef<HTMLInputElement, CheckboxProps>(function Checkbox(
  { label, className, wrapperClassName, disabled, indeterminate, ...rest },
  forwardedRef,
) {
  // indeterminate 需要 imperative 设置，React 不直接受控
  const innerRef = useRef<HTMLInputElement | null>(null);
  useEffect(() => {
    if (innerRef.current) {
      innerRef.current.indeterminate = Boolean(indeterminate);
    }
  }, [indeterminate]);

  const setRefs = (node: HTMLInputElement | null) => {
    innerRef.current = node;
    if (typeof forwardedRef === 'function') {
      forwardedRef(node);
    } else if (forwardedRef) {
      forwardedRef.current = node;
    }
  };

  const control = (
    <input
      ref={setRefs}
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
