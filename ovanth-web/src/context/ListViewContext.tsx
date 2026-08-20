import { createContext, useCallback, useContext, useMemo, useState, type ReactNode } from 'react';

export type ListTabKey = 'tasks' | 'skills' | 'files' | 'providers' | 'session' | 'applications';

export type ListViewState = {
  search: string;
  page: number;
  pageSize: number;
};

export const DEFAULT_LIST_VIEW: ListViewState = {
  search: '',
  page: 1,
  pageSize: 10,
};

export function createListViewState(): Record<ListTabKey, ListViewState> {
  return {
    tasks: { ...DEFAULT_LIST_VIEW },
    skills: { ...DEFAULT_LIST_VIEW },
    files: { ...DEFAULT_LIST_VIEW },
    providers: { ...DEFAULT_LIST_VIEW },
    session: { ...DEFAULT_LIST_VIEW },
    applications: { ...DEFAULT_LIST_VIEW },
  };
}

export type ListViewContextValue = {
  views: Record<ListTabKey, ListViewState>;
  update: (key: ListTabKey, patch: Partial<ListViewState>) => void;
};

const ListViewContext = createContext<ListViewContextValue | null>(null);

/**
 * 列表视图状态（搜索 / 页码 / 每页条数）提升到全局，
 * 保证跨页面切换时不丢失（等价原实现中 listView 不随 tab 重置的行为）。
 */
export function ListViewProvider({ children }: { children: ReactNode }) {
  const [views, setViews] = useState<Record<ListTabKey, ListViewState>>(() =>
    createListViewState(),
  );

  const update = useCallback((key: ListTabKey, patch: Partial<ListViewState>) => {
    setViews((prev) => ({
      ...prev,
      [key]: {
        ...prev[key],
        ...patch,
      },
    }));
  }, []);

  const value = useMemo<ListViewContextValue>(() => ({ views, update }), [views, update]);

  return <ListViewContext.Provider value={value}>{children}</ListViewContext.Provider>;
}

export function useListViewContext(): ListViewContextValue {
  const value = useContext(ListViewContext);
  if (!value) {
    throw new Error('useListViewContext 必须在 <ListViewProvider> 内部使用');
  }
  return value;
}
