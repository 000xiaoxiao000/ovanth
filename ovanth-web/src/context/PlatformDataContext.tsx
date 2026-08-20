import {
  createContext,
  useCallback,
  useContext,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import type { ConfigResponse, ProviderItem } from '@/api';
import type { RequestCtx } from '@/services/types';
import {
  getConfig,
  listProviders,
  saveProvider as saveProviderApi,
  type ProviderFormValue,
} from '@/services/platformService';

export type PlatformDataContextValue = {
  /** 当前模型列表 */
  providers: ProviderItem[];
  /** 当前平台生效配置 */
  config: ConfigResponse | null;
  /** 重新加载模型列表 */
  refreshProviders: () => Promise<void>;
  /** 重新加载平台配置 */
  refreshConfig: () => Promise<void>;
  /** 保存模型设置并同步刷新列表与平台配置，返回刷新后的模型列表 */
  saveProvider: (form: ProviderFormValue) => Promise<ProviderItem[]>;
};

const PlatformDataContext = createContext<PlatformDataContextValue | null>(null);

/**
 * 平台级数据共享上下文。
 *
 * 把「模型设置」与「平台信息」两个页面需要的数据提到全局，
 * 避免路由切换后各自为政，确保保存模型后能即时反映到平台信息中。
 */
export function PlatformDataProvider({
  children,
  ctx,
}: {
  children: ReactNode;
  ctx: RequestCtx;
}) {
  const [providers, setProviders] = useState<ProviderItem[]>([]);
  const [config, setConfig] = useState<ConfigResponse | null>(null);

  const refreshProviders = useCallback(async () => {
    const data = await listProviders(ctx);
    setProviders(data);
  }, [ctx]);

  const refreshConfig = useCallback(async () => {
    const data = await getConfig(ctx);
    setConfig(data);
  }, [ctx]);

  const saveProvider = useCallback(
    async (form: ProviderFormValue) => {
      await saveProviderApi(ctx, form);
      // 保存后同时刷新两侧数据，保证平台信息与模型设置一致
      const [nextProviders, nextConfig] = await Promise.all([
        listProviders(ctx),
        getConfig(ctx),
      ]);
      setProviders(nextProviders);
      setConfig(nextConfig);
      return nextProviders;
    },
    [ctx],
  );

  const value = useMemo<PlatformDataContextValue>(
    () => ({
      providers,
      config,
      refreshProviders,
      refreshConfig,
      saveProvider,
    }),
    [providers, config, refreshProviders, refreshConfig, saveProvider],
  );

  return (
    <PlatformDataContext.Provider value={value}>
      {children}
    </PlatformDataContext.Provider>
  );
}

export function usePlatformData(): PlatformDataContextValue {
  const value = useContext(PlatformDataContext);
  if (!value) {
    throw new Error('usePlatformData 必须在 <PlatformDataProvider> 内部使用');
  }
  return value;
}

/**
 * 辅助函数：把 ProviderItem 转成表单可编辑的值。
 * 注意 apiKey 永远清空，因为接口不返回真实密钥，只能由用户重新输入或留空保持原值。
 */
export function providerToFormValue(item: ProviderItem): ProviderFormValue {
  return {
    name: item.name,
    providerType: item.providerType,
    baseUrl: item.baseUrl,
    model: item.model,
    apiKey: '',
    maxTokens: item.maxTokens,
    temperature: item.temperature,
    timeoutSeconds: item.timeoutSeconds,
    enabled: item.enabled,
    defaultProvider: item.defaultProvider,
    apiKeyConfigured: item.apiKeyConfigured,
  };
}
