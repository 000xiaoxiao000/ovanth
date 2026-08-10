import { useEffect } from 'react';
import { cn } from '@/lib/cn';
import { NAV_GROUPS } from '@/constants/nav';
import { SidebarNavItem } from '@/layout/SidebarNavItem';
import { CloseIcon, SparklesIcon } from '@/components/ui/icons';

export type SidebarProps = {
  /** 小屏下抽屉是否展开 */
  open: boolean;
  onClose: () => void;
};

/**
 * 左侧固定导航（240px）。大屏常驻，小屏以抽屉形式弹出。
 */
export function Sidebar({ open, onClose }: SidebarProps) {
  useEffect(() => {
    if (!open) return undefined;
    function onKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        onClose();
      }
    }
    document.addEventListener('keydown', onKeyDown);
    return () => document.removeEventListener('keydown', onKeyDown);
  }, [open, onClose]);

  return (
    <>
      {open ? (
        <div
          role="presentation"
          onClick={onClose}
          className="fixed inset-0 z-drawer bg-ink-900/30 animate-fade-in lg:hidden"
        />
      ) : null}

      <aside
        className={cn(
          'fixed inset-y-0 left-0 z-drawer flex w-sidebar flex-col border-r border-line bg-surface transition-transform lg:translate-x-0',
          open ? 'translate-x-0' : '-translate-x-full',
        )}
      >
        <div className="flex h-header shrink-0 items-center gap-2.5 border-b border-line px-4">
          <span className="flex h-7 w-7 items-center justify-center rounded-md bg-brand-600 text-ink-0">
            <SparklesIcon size={16} />
          </span>
          <div className="min-w-0 flex-1">
            <p className="truncate text-base font-semibold text-ink-900">Ovanth</p>
            <p className="truncate text-2xs text-ink-400">智能任务控制台</p>
          </div>
          <button
            type="button"
            aria-label="收起导航"
            onClick={onClose}
            className="rounded p-1.5 text-ink-400 transition hover:bg-muted hover:text-ink-700 lg:hidden"
          >
            <CloseIcon size={16} />
          </button>
        </div>

        <nav className="flex-1 overflow-y-auto px-3 py-4">
          {NAV_GROUPS.map((group) => (
            <div key={group.key} className="mb-5 last:mb-0">
              <p className="mb-1.5 px-2 text-2xs font-medium uppercase tracking-wide text-ink-400">
                {group.title}
              </p>
              <ul className="flex flex-col gap-0.5">
                {group.items.map((item) => (
                  <li key={item.key}>
                    <SidebarNavItem item={item} onNavigate={onClose} />
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </nav>

        <div className="shrink-0 border-t border-line px-4 py-3">
          <p className="text-2xs leading-4 text-ink-400">
            任务记录 · 能力资产 · 平台设置
            <br />
            统一在此完成配置与追溯
          </p>
        </div>
      </aside>
    </>
  );
}
