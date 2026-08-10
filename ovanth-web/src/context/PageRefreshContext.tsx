import {
  createContext,
  useCallback,
  useContext,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react';

export type PageRefreshFn = () => void | Promise<void>;

export type PageRefreshContextValue = {
  /** 页面挂载时注册自己的 reload，返回注销函数 */
  register: (fn: PageRefreshFn) => () => void;
  /** 顶栏「刷新」按钮调用，等价原 reloadCurrentTab() */
  refresh: () => Promise<void>;
  refreshing: boolean;
  /** 当前是否有页面注册了刷新能力 */
  available: boolean;
};

const PageRefreshContext = createContext<PageRefreshContextValue | null>(null);

export function PageRefreshProvider({ children }: { children: ReactNode }) {
  const fnRef = useRef<PageRefreshFn | null>(null);
  const [available, setAvailable] = useState<boolean>(false);
  const [refreshing, setRefreshing] = useState<boolean>(false);

  const register = useCallback((fn: PageRefreshFn) => {
    fnRef.current = fn;
    setAvailable(true);
    return () => {
      if (fnRef.current === fn) {
        fnRef.current = null;
        setAvailable(false);
      }
    };
  }, []);

  const refresh = useCallback(async () => {
    const fn = fnRef.current;
    if (!fn) return;
    setRefreshing(true);
    try {
      await fn();
    } finally {
      setRefreshing(false);
    }
  }, []);

  const value = useMemo<PageRefreshContextValue>(
    () => ({ register, refresh, refreshing, available }),
    [register, refresh, refreshing, available],
  );

  return <PageRefreshContext.Provider value={value}>{children}</PageRefreshContext.Provider>;
}

export function usePageRefresh(): PageRefreshContextValue {
  const value = useContext(PageRefreshContext);
  if (!value) {
    throw new Error('usePageRefresh 必须在 <PageRefreshProvider> 内部使用');
  }
  return value;
}
