import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import { DEFAULT_API_BASE, STORAGE_KEY } from '@/constants/options';
import { loadStorage, saveStorage } from '@/lib/storage';
import { getHealth } from '@/services/platformService';
import type { RequestCtx } from '@/services/types';

export type ConsoleContextValue = {
  apiBase: string;
  token: string;
  tenantId: string;
  health: string;
  ctx: RequestCtx;
  setApiBase: (value: string) => void;
  setToken: (value: string) => void;
  setTenantId: (value: string) => void;
  refreshHealth: () => Promise<void>;
};

const ConsoleContext = createContext<ConsoleContextValue | null>(null);

export function ConsoleProvider({ children }: { children: ReactNode }) {
  const [apiBase, setApiBase] = useState<string>(() =>
    loadStorage(STORAGE_KEY.apiBase, DEFAULT_API_BASE),
  );
  const [token, setToken] = useState<string>(() => loadStorage(STORAGE_KEY.token, ''));
  const [tenantId, setTenantId] = useState<string>(() =>
    loadStorage(STORAGE_KEY.tenantId, 'default'),
  );
  const [health, setHealth] = useState<string>('unknown');

  // 与原实现一致：三个状态变化即写回 localStorage
  useEffect(() => {
    saveStorage(STORAGE_KEY.apiBase, apiBase);
  }, [apiBase]);

  useEffect(() => {
    saveStorage(STORAGE_KEY.token, token);
  }, [token]);

  useEffect(() => {
    saveStorage(STORAGE_KEY.tenantId, tenantId);
  }, [tenantId]);

  const refreshHealth = useCallback(async () => {
    const result = await getHealth(apiBase);
    setHealth(result);
  }, [apiBase]);

  useEffect(() => {
    void refreshHealth();
  }, [refreshHealth]);

  const ctx = useMemo<RequestCtx>(
    () => ({ apiBase, token, tenantId }),
    [apiBase, token, tenantId],
  );

  const value = useMemo<ConsoleContextValue>(
    () => ({
      apiBase,
      token,
      tenantId,
      health,
      ctx,
      setApiBase,
      setToken,
      setTenantId,
      refreshHealth,
    }),
    [apiBase, token, tenantId, health, ctx, refreshHealth],
  );

  return <ConsoleContext.Provider value={value}>{children}</ConsoleContext.Provider>;
}

export function useConsole(): ConsoleContextValue {
  const value = useContext(ConsoleContext);
  if (!value) {
    throw new Error('useConsole 必须在 <ConsoleProvider> 内部使用');
  }
  return value;
}
