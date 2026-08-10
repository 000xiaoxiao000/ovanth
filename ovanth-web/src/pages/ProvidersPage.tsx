import { useCallback, useEffect, useState } from 'react';
import type { ProviderItem } from '@/api';
import { Button } from '@/components/ui/Button';
import { Card } from '@/components/ui/Card';
import { SearchBar } from '@/components/ui/SearchBar';
import { RefreshIcon } from '@/components/ui/icons';
import { ProviderForm } from '@/components/business/ProviderForm';
import { ProviderTable } from '@/components/business/ProviderTable';
import { MODEL_PRESETS, PAGE_SIZE_OPTIONS } from '@/constants/options';
import { useConsole } from '@/context/ConsoleContext';
import { usePageRefresh } from '@/context/PageRefreshContext';
import { useToast } from '@/context/ToastContext';
import { useAsyncAction } from '@/hooks/useAsyncAction';
import { useListView } from '@/hooks/useListView';
import { listProviders, saveProvider, type ProviderFormValue } from '@/services/platformService';

const DEFAULT_PROVIDER_FORM: ProviderFormValue = {
  name: 'default',
  providerType: 'OPENAI_COMPATIBLE',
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
  const { ctx } = useConsole();
  const { notify } = useToast();
  const { register } = usePageRefresh();
  const { loading, run } = useAsyncAction();

  const [providers, setProviders] = useState<ProviderItem[]>([]);
  const [form, setForm] = useState<ProviderFormValue>({ ...DEFAULT_PROVIDER_FORM });

  const refreshProviders = useCallback(async () => {
    await run(
      async () => {
        const data = await listProviders(ctx);
        setProviders(data);
      },
      // 与原实现一致：失败时清空列表
      { onError: () => setProviders([]) },
    );
  }, [ctx, run]);

  useEffect(() => {
    void refreshProviders();
  }, [refreshProviders]);

  useEffect(() => register(() => refreshProviders()), [register, refreshProviders]);

  const handleChange = useCallback((patch: Partial<ProviderFormValue>) => {
    setForm((prev) => ({ ...prev, ...patch }));
  }, []);

  /** 与原 applyModelPreset 行为一致：仅在命中预设时回填。 */
  const handleApplyPreset = useCallback((model: string) => {
    const preset = MODEL_PRESETS.find((item) => item.model === model);
    if (!preset) return;
    setForm((prev) => ({
      ...prev,
      name: preset.name,
      providerType: 'OPENAI_COMPATIBLE',
      baseUrl: preset.baseUrl,
      model: preset.model,
    }));
  }, []);

  const handleSubmit = useCallback(async () => {
    await run(async () => {
      await saveProvider(ctx, form);
      notify('模型设置已保存', 'ok');
      await refreshProviders();
    });
  }, [ctx, form, notify, refreshProviders, run]);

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

        <ProviderTable rows={view.items} loading={loading && !providers.length} />
      </Card>

      <Card title="新增或更新模型" className="xl:self-start">
        <ProviderForm
          value={form}
          onChange={handleChange}
          onApplyPreset={handleApplyPreset}
          onSubmit={() => void handleSubmit()}
          submitting={loading}
        />
      </Card>
    </div>
  );
}
