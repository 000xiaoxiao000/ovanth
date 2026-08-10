import type { ReactNode } from 'react';
import { cn } from '@/lib/cn';

export type CardProps = {
  title?: ReactNode;
  extra?: ReactNode;
  padded?: boolean;
  className?: string;
  bodyClassName?: string;
  children: ReactNode;
};

export function Card({
  title,
  extra,
  padded = true,
  className,
  bodyClassName,
  children,
}: CardProps) {
  return (
    <section className={cn('rounded-lg border border-line bg-surface shadow-card', className)}>
      {(title || extra) && (
        <CardHeader>
          {typeof title === 'string' ? (
            <h3 className="text-md font-semibold text-ink-900">{title}</h3>
          ) : (
            title
          )}
          {extra ? <div className="flex items-center gap-2">{extra}</div> : null}
        </CardHeader>
      )}
      <div className={cn(padded ? 'p-4 md:p-5' : '', bodyClassName)}>{children}</div>
    </section>
  );
}

export function CardHeader({
  children,
  className,
}: {
  children: ReactNode;
  className?: string;
}) {
  return (
    <header
      className={cn(
        'flex min-h-[52px] items-center justify-between gap-3 border-b border-line px-4 py-3 md:px-5',
        className,
      )}
    >
      {children}
    </header>
  );
}

export function CardBody({ children, className }: { children: ReactNode; className?: string }) {
  return <div className={cn('p-4 md:p-5', className)}>{children}</div>;
}

export function CardFooter({ children, className }: { children: ReactNode; className?: string }) {
  return (
    <footer
      className={cn(
        'flex items-center justify-end gap-2 border-t border-line px-4 py-3 md:px-5',
        className,
      )}
    >
      {children}
    </footer>
  );
}
