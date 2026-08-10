import type { ConfigResponse } from '@/api';
import { DescriptionList, type DescriptionItem } from '@/components/ui/DescriptionList';
import { EmptyState } from '@/components/ui/EmptyState';
import { StatusTag } from '@/components/ui/StatusTag';
import { SettingsIcon } from '@/components/ui/icons';
import {
  MAX_TOKENS_OPTIONS,
  MODEL_PRESETS,
  TEMPERATURE_OPTIONS,
  TIMEOUT_OPTIONS,
} from '@/constants/options';
import { numberOptionLabel, optionLabel } from '@/lib/format';

export type ConfigOverviewProps = {
  config: ConfigResponse | null;
};

/** 平台信息：当前生效的模型配置与外部系统状态。 */
export function ConfigOverview({ config }: ConfigOverviewProps) {
  if (!config) {
    return <EmptyState icon={<SettingsIcon size={20} />} title="暂无配置" compact />;
  }

  const items: DescriptionItem[] = [
    { label: '默认模型', value: optionLabel(MODEL_PRESETS, config.model.model) },
    {
      label: '模型地址',
      value: <span className="break-all font-mono text-sm">{config.model.baseUrl}</span>,
    },
    { label: '回复长度', value: numberOptionLabel(MAX_TOKENS_OPTIONS, config.model.maxTokens) },
    { label: '回答风格', value: numberOptionLabel(TEMPERATURE_OPTIONS, config.model.temperature) },
    { label: '等待时间', value: numberOptionLabel(TIMEOUT_OPTIONS, config.model.timeoutSeconds) },
    {
      label: '访问密钥',
      value: (
        <StatusTag tone={config.model.apiKeyConfigured ? 'success' : 'warning'} size="sm">
          {config.model.apiKeyConfigured ? '已配置' : '未配置'}
        </StatusTag>
      ),
    },
    {
      label: '外部系统地址',
      value: <span className="break-all font-mono text-sm">{config.toolGateway.baseUrl}</span>,
    },
    {
      label: '自动读取外部系统',
      value: (
        <StatusTag tone={config.toolGateway.discoverable ? 'success' : 'neutral'} size="sm">
          {config.toolGateway.discoverable ? '已开启' : '未开启'}
        </StatusTag>
      ),
    },
  ];

  return <DescriptionList items={items} />;
}
