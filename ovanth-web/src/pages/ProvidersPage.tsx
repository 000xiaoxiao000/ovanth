import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import type { ProviderItem } from '@/api';
import { Button } from '@/components/ui/Button';
import { Card } from '@/components/ui/Card';
import { SearchBar } from '@/components/ui/SearchBar';
import { RefreshIcon } from '@/components/ui/icons';
import { ProviderForm } from '@/components/business/ProviderForm';
import { ProviderTable } from '@/components/business/ProviderTable';
import { PAGE_SIZE_OPTIONS, PROVIDER_PRESETS, PROVIDER_TYPE } from '@/constants/options';
import { useConsole } from '@/context/ConsoleContext';
import { usePageRefresh } from '@/context/PageRefreshContext';
import {
  providerToFormValue,
  usePlatformData,
} from '@/context/PlatformDataContext';
import { useToast } from '@/context/ToastContext';
import { useAsyncAction } from '@/hooks/useAsyncAction';
import { useListView } from '@/hooks/useListView';
import { getProviderSecret, type ProviderFormValue } from '@/services/platformService';

const DEFAULT_PROVIDER_FORM: ProviderFormValue = {
  name: 'deepseek-chat',
  providerKey: 'deepseek',
  providerType: PROVIDER_TYPE.COMPATIBLE,
  baseUrl: 'https://api.deepseek.com/v1',
  model: 'deepseek-chat',
  apiKey: '',
  maxTokens: 4096,
  temperature: 0.2,
  timeoutSeconds: 120,
  enabled: true,
  defaultProvider: true,
};

/** 模型设置：列表 + 新增/更新表单。 */
export function ProvidersPage() {
  const { notify } = useToast();
  const { register } = usePageRefresh();
  const { loading, run } = useAsyncAction();
  const { ctx } = useConsole();
  const { providers, refreshProviders, saveProvider } = usePlatformData();

  const [form, setForm] = useState<ProviderFormValue>({ ...DEFAULT_PROVIDER_FORM });
  const [secretResetKey, setSecretResetKey] = useState(0);
  const initializedRef = useRef<boolean>(false);

  /**
   * 页面首次加载或切换回来后，用当前真实配置回填表单：
   * - 优先取 defaultProvider
   * - 其次取列表第一项
   * - 都没有才回退到硬编码默认值
   *
   * 使用 initializedRef 避免用户在编辑过程中被自动刷新覆盖；
   * 保存成功后会用最新的 default provider 重新同步表单。
   */
  useEffect(() => {
    if (initializedRef.current || providers.length === 0) return;
    const current = providers.find((p) => p.defaultProvider) || providers[0];
    setForm(providerToFormValue(current));
    initializedRef.current = true;
  }, [providers]);

  useEffect(() => {
    void run(
      async () => {
        await refreshProviders();
      },
      // 与原实现一致：失败时由 useAsyncAction 统一 toast，列表由 context 内部处理
      { onError: () => {} },
    );
  }, [refreshProviders, run]);

  useEffect(() => register(() => refreshProviders()), [register, refreshProviders]);

  const handleChange = useCallback((patch: Partial<ProviderFormValue>) => {
    setForm((prev) => ({ ...prev, ...patch }));
  }, []);

  /** 点击列表中的模型行，把该行数据回填到右侧表单进行编辑。 */
  const handleRowClick = useCallback((row: ProviderItem) => {
    setForm(providerToFormValue(row));
    setSecretResetKey((prev) => prev + 1);
  }, []);

  /** 选择提供商预设：回填接口地址与 providerType；自定义则不预设地址。 */
  const handleSelectProvider = useCallback((providerKey: string) => {
    const preset = PROVIDER_PRESETS.find((item) => item.key === providerKey);
    if (!preset) return;
    setForm((prev) => ({
      ...prev,
      providerKey: preset.key,
      providerType: preset.key === 'custom' ? PROVIDER_TYPE.CUSTOM : PROVIDER_TYPE.COMPATIBLE,
      baseUrl: preset.key === 'custom' ? prev.baseUrl : preset.baseUrl,
    }));
  }, []);

  const handleSubmit = useCallback(async () => {
    await run(async () => {
      // 保存成功后端回显明文 apiKey，直接用它回填表单，确保访问密钥正确显示
      const saved = await saveProvider(form);
      notify('模型设置已保存', 'ok');
      setForm(providerToFormValue(saved));
      setSecretResetKey((prev) => prev + 1);
    });
  }, [form, notify, run, saveProvider]);

  const handleRevealSecret = useCallback(async () => {
    return getProviderSecret(ctx, form.name);
  }, [ctx, form.name]);

  /** 当前正在编辑的模型，用于列表高亮（按模型名称匹配）。 */
  const selectedProvider = useMemo(
    () => providers.find((p) => (p.model || p.name) === (form.model || form.name)),
    [providers, form.model, form.name],
  );

  const view = useListView<ProviderItem>('providers', providers, (item) => [
    item.id,
    item.name,
    item.providerType,
    item.baseUrl,
    item.model,
    item.defaultProvider ? '当前' : '',
    item.enabled ? '启用' : '停用',
  ]);

  return (
    <div className="grid grid-cols-1 gap-4 xl:grid-cols-[minmax(0,1fr)_480px]">
      <Card
        title="模型列表"
        extra={
          <Button
            variant="secondary"
            size="sm"
            icon={<RefreshIcon size={14} />}
            loading={loading}
            onClick={() => void refreshProviders()}
          >
            刷新列表
          </Button>
        }
      >
        <SearchBar
          className="mb-3"
          value={view.state.search}
          onChange={(value) => view.setState({ search: value, page: 1 })}
          placeholder="搜索名称、模型、地址、类型"
          pageSize={view.state.pageSize}
          onPageSizeChange={(size) => view.setState({ pageSize: size, page: 1 })}
          pageSizeOptions={PAGE_SIZE_OPTIONS}
          total={view.total}
          start={view.start}
          end={view.end}
          currentPage={view.currentPage}
          pageCount={view.pageCount}
          onPageChange={(page) => view.setState({ page })}
        />

        <ProviderTable
          rows={view.items}
          loading={loading && !providers.length}
          onRowClick={handleRowClick}
          selectedKey={selectedProvider ? String(selectedProvider.id) : undefined}
        />
      </Card>

      <Card title="新增或更新模型" className="xl:self-start">
        <ProviderForm
          value={form}
          secretResetKey={secretResetKey}
          onChange={handleChange}
          onSelectProvider={handleSelectProvider}
          onSubmit={() => void handleSubmit()}
          submitting={loading}
          onRevealSecret={handleRevealSecret}
        />
      </Card>
    </div>
  );
}
