import { forwardRef, type TextareaHTMLAttributes } from 'react';
import { cn } from '@/lib/cn';

export type TextareaProps = TextareaHTMLAttributes<HTMLTextAreaElement> & {
  invalid?: boolean;
};

export const Textarea = forwardRef<HTMLTextAreaElement, TextareaProps>(function Textarea(
  { invalid = false, className, rows = 4, ...rest },
  ref,
) {
  return (
    <textarea
      ref={ref}
      rows={rows}
      className={cn(
        'block min-h-[84px] w-full resize-y rounded border bg-surface px-3 py-2 text-base leading-6 text-ink-900 transition',
        'placeholder:text-ink-400',
        'focus:outline-none focus:shadow-focus',
        'disabled:cursor-not-allowed disabled:bg-subtle disabled:text-ink-400',
        invalid ? 'border-danger focus:border-danger' : 'border-line focus:border-brand-500',
        className,
      )}
      {...rest}
    />
  );
});
