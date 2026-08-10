import { useCallback, useEffect, useState } from 'react';
import type { ConfigResponse } from '@/api';
import { Button } from '@/components/ui/Button';
import { Card } from '@/components/ui/Card';
import { CodeBlock } from '@/components/ui/CodeBlock';
import { EmptyState } from '@/components/ui/EmptyState';
import { RefreshIcon } from '@/components/ui/icons';
import { ConfigOverview } from '@/components/business/ConfigOverview';
import { useConsole } from '@/context/ConsoleContext';
import { usePageRefresh } from '@/context/PageRefreshContext';
import { useAsyncAction } from '@/hooks/useAsyncAction';
import { pretty } from '@/lib/format';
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

  const hasTools =
    !!config?.toolGateway.tools &&
    !(Array.isArray(config.toolGateway.tools) && config.toolGateway.tools.length === 0);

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
          {config?.toolGateway.discoverable
            ? '平台会自动读取可用的外部系统。'
            : '暂未开启自动读取外部系统。'}
        </p>
        {hasTools ? (
          <CodeBlock content={pretty(config?.toolGateway.tools)} maxHeight={360} />
        ) : (
          <EmptyState title="暂无外部系统信息" compact />
        )}
      </Card>
    </div>
  );
}
