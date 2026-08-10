import { useState } from 'react';
import { useLocation } from 'react-router-dom';
import { Button } from '@/components/ui/Button';
import { IconButton } from '@/components/ui/IconButton';
import { StatusTag } from '@/components/ui/StatusTag';
import { MenuIcon, RefreshIcon, SettingsIcon } from '@/components/ui/icons';
import { findNavItemByPath } from '@/constants/nav';
import { TENANT_OPTIONS } from '@/constants/options';
import { useConsole } from '@/context/ConsoleContext';
import { usePageRefresh } from '@/context/PageRefreshContext';
import { optionLabel } from '@/lib/format';
import { SettingsDialog } from '@/layout/SettingsDialog';

export type HeaderProps = {
  onMenuClick: () => void;
};

/** 平台状态 -> 语义色 */
function healthTone(health: string): 'success' | 'danger' | 'neutral' {
  if (health === '正常') return 'success';
  if (health === '异常') return 'danger';
  return 'neutral';
}

function healthLabel(health: string): string {
  if (health === '正常' || health === '异常') return health;
  return '检测中';
}

/**
 * 顶部栏（56px）：当前页标题、平台状态、刷新与设置入口。
 */
export function Header({ onMenuClick }: HeaderProps) {
  const location = useLocation();
  const { health, tenantId } = useConsole();
  const { refresh, refreshing, available } = usePageRefresh();
  const [settingsOpen, setSettingsOpen] = useState<boolean>(false);

  const navItem = findNavItemByPath(location.pathname);
  const title = navItem?.label ?? 'Ovanth 控制台';
  const desc = navItem?.desc ?? '任务记录、会话历史、模型设置、业务能力、版本发布与接入';

  return (
    <>
      <header className="sticky top-0 z-30 flex h-header items-center gap-3 border-b border-line bg-surface/90 px-4 backdrop-blur lg:px-6">
        <IconButton
          icon={<MenuIcon size={18} />}
          label="展开导航"
          onClick={onMenuClick}
          className="lg:hidden"
        />

        <div className="min-w-0 flex-1">
          <h1 className="truncate text-md font-semibold leading-5 text-ink-900">{title}</h1>
          <p className="hidden truncate text-xs text-ink-400 sm:block">{desc}</p>
        </div>

        <div className="flex shrink-0 items-center gap-2">
          <StatusTag tone="neutral" size="sm" className="hidden md:inline-flex">
            {optionLabel(TENANT_OPTIONS, tenantId)}
          </StatusTag>
          <StatusTag tone={healthTone(health)} size="sm" dot>
            平台{healthLabel(health)}
          </StatusTag>
          <Button
            variant="secondary"
            size="sm"
            icon={<RefreshIcon size={14} />}
            loading={refreshing}
            disabled={!available}
            onClick={() => void refresh()}
          >
            <span className="hidden sm:inline">刷新</span>
          </Button>
          <IconButton
            icon={<SettingsIcon size={16} />}
            label="连接设置"
            variant="secondary"
            onClick={() => setSettingsOpen(true)}
          />
        </div>
      </header>

      <SettingsDialog open={settingsOpen} onClose={() => setSettingsOpen(false)} />
    </>
  );
}
