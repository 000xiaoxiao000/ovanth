import { useCallback, useEffect, useState } from 'react';
import type { ConfigResponse } from '@/api';
import { Button } from '@/components/ui/Button';
import { Card } from '@/components/ui/Card';
import { EmptyState } from '@/components/ui/EmptyState';
import { cn } from '@/lib/cn';
import { RefreshIcon } from '@/components/ui/icons';
import { ConfigOverview } from '@/components/business/ConfigOverview';
import { useConsole } from '@/context/ConsoleContext';
import { usePageRefresh } from '@/context/PageRefreshContext';
import { useAsyncAction } from '@/hooks/useAsyncAction';
import { getConfig } from '@/services/platformService';

/** 平台信息：查看当前生效配置与外部系统状态。 */
export function ConfigPage() {
  const { ctx } = useConsole();
  const { register } = usePageRefresh();
  const { loading, run } = useAsyncAction();
  const [config, setConfig] = useState<ConfigResponse | null>(null);

  const refreshConfig = useCallback(async () => {
    const data = await run(() => getConfig(ctx));
    if (data) {
      setConfig(data);
    }
  }, [ctx, run]);

  useEffect(() => {
    void refreshConfig();
  }, [refreshConfig]);

  useEffect(() => register(() => refreshConfig()), [register, refreshConfig]);

  return (
    <div className="grid grid-cols-1 gap-4 xl:grid-cols-2">
      <Card
        title="平台信息"
        extra={
          <Button
            variant="secondary"
            size="sm"
            icon={<RefreshIcon size={14} />}
            loading={loading}
            onClick={() => void refreshConfig()}
          >
            刷新
          </Button>
        }
      >
        <ConfigOverview config={config} />
      </Card>

      <Card title="外部系统" className="xl:self-start">
        <p className="mb-3 text-base text-ink-700">
          连接器由 ovanth 统一托管，业务线无需自存任何外部平台 token。配置后会在 oAT 业务线「从平台同步」区域可选可用。
        </p>
        {config?.connectors && config.connectors.length > 0 ? (
          <ul className="flex flex-col gap-2">
            {config.connectors.map((c) => (
              <li
                key={c.connectorId}
                className="flex items-center justify-between gap-3 rounded-md border border-line px-3 py-2.5"
              >
                <div className="min-w-0 flex-1">
                  <div className="flex items-center gap-2 text-sm font-medium text-ink-900">
                    <span>{c.displayName || c.connectorId}</span>
                    <span className="rounded bg-subtle px-2 py-0.5 text-xs text-ink-500">{c.type}</span>
                  </div>
                  <div className="truncate text-xs text-ink-500">ID：{c.connectorId}</div>
                </div>
                <span
                  className={cn(
                    'shrink-0 rounded-full px-2 py-0.5 text-xs font-semibold',
                    c.enabled
                      ? 'bg-success/10 text-success'
                      : 'bg-line-soft text-ink-500',
                  )}
                >
                  {c.enabled ? '已启用' : '已停用'}
                </span>
              </li>
            ))}
          </ul>
        ) : (
          <EmptyState
            title="尚未配置连接器"
            description="请在 ovanth 控制台通过 POST /api/console/connectors 新建（需 tenantId + connectorId + type + configJson + secretJson）。"
            compact
          />
        )}
      </Card>
    </div>
  );
}
