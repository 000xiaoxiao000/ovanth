import { useEffect, type ReactNode } from 'react';
import { createPortal } from 'react-dom';
import { IconButton } from '@/components/ui/IconButton';
import { CloseIcon } from '@/components/ui/icons';

export type DrawerProps = {
  open: boolean;
  onClose: () => void;
  title?: ReactNode;
  description?: ReactNode;
  width?: number;
  footer?: ReactNode;
  children: ReactNode;
};

export function Drawer({
  open,
  onClose,
  title,
  description,
  width = 520,
  footer,
  children,
}: DrawerProps) {
  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onClose();
    };
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.body.style.overflow = previousOverflow;
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [open, onClose]);

  if (!open) return null;

  return createPortal(
    <div className="fixed inset-0 z-drawer">
      <div className="absolute inset-0 animate-fade-in bg-ink-900/30" onClick={onClose} />
      <aside
        role="dialog"
        aria-modal="true"
        style={{ width: `min(${width}px, 100%)` }}
        className="absolute right-0 top-0 flex h-full animate-slide-in-right flex-col border-l border-line bg-surface shadow-modal"
      >
        <header className="flex shrink-0 items-start justify-between gap-3 border-b border-line px-5 py-4">
          <div className="min-w-0 flex-1">
            {title ? <h2 className="truncate text-lg font-semibold text-ink-900">{title}</h2> : null}
            {description ? <p className="mt-1 text-sm text-ink-500 break-words">{description}</p> : null}
          </div>
          <IconButton icon={<CloseIcon size={16} />} label="关闭" onClick={onClose} />
        </header>

        <div className="flex-1 overflow-y-auto px-5 py-4 min-w-0 break-words">{children}</div>

        {footer ? (
          <footer className="flex shrink-0 items-center justify-end gap-2 border-t border-line px-5 py-3.5">
            {footer}
          </footer>
        ) : null}
      </aside>
    </div>,
    document.body,
  );
}
