import { useEffect, useState } from 'react';
import { createPortal } from 'react-dom';
import { cn } from '@/lib/cn';
import { AlertIcon, CheckCircleIcon, CloseIcon } from '@/components/ui/icons';

/** 与原实现一致：'ok' 成功提示、'err' 失败提示 */
export type ToastKind = 'ok' | 'err';

export type ToastEntry = {
  id: string;
  text: string;
  kind: ToastKind;
};

export type ToasterProps = {
  toasts: ToastEntry[];
  onDismiss: (id: string) => void;
};

const KIND_STYLE: Record<ToastKind, string> = {
  ok: 'border-success-ring bg-surface text-ink-900',
  err: 'border-danger-ring bg-surface text-ink-900',
};

const KIND_ICON_STYLE: Record<ToastKind, string> = {
  ok: 'text-success',
  err: 'text-danger',
};

/**
 * 右下角轻提示容器。使用 Portal 挂到 body，避免被布局容器裁剪。
 */
export function Toaster({ toasts, onDismiss }: ToasterProps) {
  const [mounted, setMounted] = useState<boolean>(false);

  useEffect(() => {
    setMounted(true);
  }, []);

  if (!mounted || typeof document === 'undefined') {
    return null;
  }

  return createPortal(
    <div className="pointer-events-none fixed bottom-5 right-5 z-toast flex w-[min(560px,calc(100vw-40px))] flex-col gap-2">
      {toasts.map((toast) => (
        <div
          key={toast.id}
          role="status"
          aria-live="polite"
          className={cn(
            'pointer-events-auto flex items-start gap-2.5 rounded-lg border px-3.5 py-3 shadow-pop animate-slide-up',
            KIND_STYLE[toast.kind],
          )}
        >
          <span className={cn('mt-0.5 shrink-0', KIND_ICON_STYLE[toast.kind])}>
            {toast.kind === 'ok' ? <CheckCircleIcon size={16} /> : <AlertIcon size={16} />}
          </span>
          <p className="min-w-0 flex-1 break-all text-sm leading-5">{toast.text}</p>
          <button
            type="button"
            aria-label="关闭提示"
            onClick={() => onDismiss(toast.id)}
            className="-mr-1 -mt-0.5 shrink-0 rounded p-1 text-ink-400 transition hover:bg-muted hover:text-ink-700"
          >
            <CloseIcon size={14} />
          </button>
        </div>
      ))}
    </div>,
    document.body,
  );
}
