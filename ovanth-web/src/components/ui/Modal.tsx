import { useEffect, useRef, type ReactNode } from 'react';
import { createPortal } from 'react-dom';
import { cn } from '@/lib/cn';
import { IconButton } from '@/components/ui/IconButton';
import { CloseIcon } from '@/components/ui/icons';

export type ModalSize = 'sm' | 'md' | 'lg' | 'xl' | 'full';

export type ModalProps = {
  open: boolean;
  onClose: () => void;
  title?: ReactNode;
  description?: ReactNode;
  footer?: ReactNode;
  size?: ModalSize;
  closeOnOverlay?: boolean;
  children: ReactNode;
};

const SIZE_CLASS: Record<ModalSize, string> = {
  sm: 'max-w-[420px]',
  md: 'max-w-[560px]',
  lg: 'max-w-[760px]',
  xl: 'max-w-[1024px]',
  full: 'max-w-[min(1280px,calc(100vw-32px))]',
};

export function Modal({
  open,
  onClose,
  title,
  description,
  footer,
  size = 'md',
  closeOnOverlay = true,
  children,
}: ModalProps) {
  const panelRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!open) return undefined;

    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.stopPropagation();
        onClose();
        return;
      }
      if (event.key !== 'Tab') return;
      const panel = panelRef.current;
      if (!panel) return;
      const focusable = panel.querySelectorAll<HTMLElement>(
        'a[href],button:not([disabled]),textarea:not([disabled]),input:not([disabled]),select:not([disabled]),[tabindex]:not([tabindex="-1"])',
      );
      if (!focusable.length) return;
      const first = focusable[0];
      const last = focusable[focusable.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    };

    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    document.addEventListener('keydown', onKeyDown);

    const timer = window.setTimeout(() => {
      const panel = panelRef.current;
      const target = panel?.querySelector<HTMLElement>(
        'input:not([type="hidden"]),textarea,select,button',
      );
      target?.focus();
    }, 0);

    return () => {
      document.body.style.overflow = previousOverflow;
      document.removeEventListener('keydown', onKeyDown);
      window.clearTimeout(timer);
    };
  }, [open, onClose]);

  if (!open) return null;

  return createPortal(
    <div
      // 用 inline style 强制把外层 z-index 拉到 9999，覆盖 Sidebar(z-drawer=40)
      // 和宿主页面任何 modal/抽屉；Tailwind JIT 在 dev 偶发漏生成 z-modal，
      // 这里硬写最稳。Modal 关闭后随 createPortal 一起从 body 移除。
      style={{ zIndex: 9999 }}
      className="fixed inset-0 z-modal flex items-start justify-center overflow-y-auto p-4 sm:items-center"
    >
      <div
        className="fixed inset-0 animate-fade-in bg-ink-900/55 backdrop-blur-[2px]"
        onClick={closeOnOverlay ? onClose : undefined}
      />
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        className={cn(
          // panel 自身限定最大高度；内容超出时只让 body 内部滚动，footer 永远可见。
          // max-h 公式：外层 p-4 占 16px 上下 + 留 16px 安全边距。
          'relative flex w-full max-h-[calc(100vh-32px)] flex-col animate-slide-up rounded-xl border border-line bg-surface shadow-modal',
          SIZE_CLASS[size],
        )}
      >
        {(title || description) && (
          <header className="flex shrink-0 items-start justify-between gap-3 border-b border-line px-5 py-4">
            <div className="min-w-0 flex-1">
              {title ? <h2 className="truncate text-lg font-semibold text-ink-900">{title}</h2> : null}
              {description ? (
                <p className="mt-1 text-sm text-ink-500 break-words">{description}</p>
              ) : null}
            </div>
            <IconButton icon={<CloseIcon size={16} />} label="关闭" onClick={onClose} />
          </header>
        )}

        {/* flex-1 + overflow-y-auto：内容长时仅 body 滚动，header/footer 锚定。 */}
        <div className="min-h-0 flex-1 overflow-y-auto px-5 py-4 break-words">{children}</div>

        {footer ? (
          <footer className="flex shrink-0 items-center justify-end gap-2 border-t border-line px-5 py-3.5">
            {footer}
          </footer>
        ) : null}
      </div>
    </div>,
    document.body,
  );
}
