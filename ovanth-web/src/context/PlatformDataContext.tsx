import {
  createContext,
  useCallback,
  useContext,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import type { ConfigResponse, ProviderItem } from '@/api';
import { PROVIDER_TYPE, providerKeyByBaseUrl } from '@/constants/options';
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
  /** 保存模型设置并同步刷新列表与平台配置，返回保存成功的单条模型设定（含明文 apiKey） */
  saveProvider: (form: ProviderFormValue) => Promise<ProviderItem>;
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
  /**
   * apiKey 明文缓存。
   *
   * 后端列表接口（GET /console/providers）出于安全不返回明文，仅返回 apiKeyConfigured 标记；
   * 但用户在保存后再次进入 /providers 时仍期望能看到刚刚保存的真实密钥，而不是"已设置"掩码。
   * 这里把后端在保存成功时回显的明文按模型 name 缓存到内存，渲染时合并进 providers，
   * 仅 session 内有效，浏览器刷新后失效，符合"前端只在内存短暂保留"的最小暴露原则。
   */
  const apiKeyCacheRef = useRef<Map<string, string>>(new Map());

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
      // 保存成功，后端回显明文 apiKey，缓存以便切换页面后再回来仍能看到
      const saved = await saveProviderApi(ctx, form);
      if (saved.apiKey) {
        apiKeyCacheRef.current.set(saved.name, saved.apiKey);
      }
      // 保存后同时刷新两侧数据，保证平台信息与模型设置一致
      const [nextProviders, nextConfig] = await Promise.all([
        listProviders(ctx),
        getConfig(ctx),
      ]);
      setProviders(nextProviders);
      setConfig(nextConfig);
      return saved;
    },
    [ctx],
  );

  /**
   * 把 apiKeyCache 中的明文补齐到 providers 上：列表项如果本身没有 apiKey 字段，
   * 则从缓存里取；缓存里也没有就保持原样（前端进入页面第一次加载时就会进入
   * "已设置"掩码态）。
   */
  const mergedProviders = useMemo<ProviderItem[]>(
    () =>
      providers.map((p) => {
        if (p.apiKey !== undefined) return p;
        const cached = apiKeyCacheRef.current.get(p.name);
        return cached !== undefined ? { ...p, apiKey: cached } : p;
      }),
    [providers],
  );

  const value = useMemo<PlatformDataContextValue>(
    () => ({
      providers: mergedProviders,
      config,
      refreshProviders,
      refreshConfig,
      saveProvider,
    }),
    [mergedProviders, config, refreshProviders, refreshConfig, saveProvider],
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
 * apiKey 在列表接口中不会返回（安全考虑），此时回退为空并进入"已设置"掩码态；
 * 但保存成功后的回显项会携带明文 apiKey，这里需要保留它，否则保存后访问密钥又变空。
 */
export function providerToFormValue(item: ProviderItem): ProviderFormValue {
  return {
    name: item.name,
    providerKey: item.providerType === PROVIDER_TYPE.CUSTOM
      ? 'custom'
      : providerKeyByBaseUrl(item.baseUrl),
    providerType: item.providerType,
    baseUrl: item.baseUrl,
    model: item.model,
    apiKey: item.apiKey ?? '',
    maxTokens: item.maxTokens,
    temperature: item.temperature,
    timeoutSeconds: item.timeoutSeconds,
    enabled: item.enabled,
    defaultProvider: item.defaultProvider,
    apiKeyConfigured: item.apiKeyConfigured,
  };
}
