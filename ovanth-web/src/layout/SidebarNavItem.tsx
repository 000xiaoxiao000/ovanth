import { NavLink } from 'react-router-dom';
import { cn } from '@/lib/cn';
import type { NavItem } from '@/constants/nav';
import { NAV_ICONS } from '@/components/ui/icons';

export type SidebarNavItemProps = {
  item: NavItem;
  /** 小屏点击后关闭抽屉 */
  onNavigate: () => void;
};

/**
 * 侧边栏单个导航项，激活态由 react-router 的 NavLink 提供。
 */
export function SidebarNavItem({ item, onNavigate }: SidebarNavItemProps) {
  const Icon = NAV_ICONS[item.icon];

  return (
    <NavLink
      to={item.path}
      title={item.desc}
      onClick={onNavigate}
      className={({ isActive }) =>
        cn(
          'flex items-center gap-2.5 rounded-md px-2 py-2 text-base transition',
          isActive
            ? 'bg-brand-50 font-medium text-brand-700'
            : 'text-ink-700 hover:bg-muted hover:text-ink-900',
        )
      }
    >
      {({ isActive }) => (
        <>
          <span className={cn('shrink-0', isActive ? 'text-brand-600' : 'text-ink-400')}>
            <Icon size={16} />
          </span>
          <span className="truncate">{item.label}</span>
        </>
      )}
    </NavLink>
  );
}
