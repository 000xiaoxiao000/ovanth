import type { ProviderItem } from '@/api';
import { Chip } from '@/components/ui/Chip';
import { DataTable, type Column } from '@/components/ui/DataTable';
import { StatusTag } from '@/components/ui/StatusTag';
import { PROVIDER_PRESETS, PROVIDER_TYPE_LABELS } from '@/constants/options';

export type ProviderTableProps = {
  rows: ProviderItem[];
  loading?: boolean;
  empty?: string;
  /** 点击某行模型，联动回填右侧表单进行编辑。 */
  onRowClick?: (row: ProviderItem) => void;
  /** 当前正在编辑的模型 id，用于高亮当前行。 */
  selectedKey?: string;
};

/** 模型列表表格。 */
export function ProviderTable({
  rows,
  loading = false,
  empty = '当前空间尚未设置模型',
  onRowClick,
  selectedKey,
}: ProviderTableProps) {
  // 根据 providerType + baseUrl 推导提供商中文标签
  const providerLabel = (row: ProviderItem): string => {
    if (row.providerType === 'CUSTOM') {
      return PROVIDER_TYPE_LABELS.CUSTOM;
    }
    const hit = PROVIDER_PRESETS.find((p) => p.baseUrl && row.baseUrl?.startsWith(p.baseUrl));
    if (hit) return hit.label;
    return PROVIDER_TYPE_LABELS[row.providerType] ?? 'OpenAI 兼容';
  };

  // 列表里的更新时间格式化（ISO 字符串 -> 本地可读）
  const formatTime = (value?: string | null): string => {
    if (!value) return '—';
    const d = new Date(value);
    if (Number.isNaN(d.getTime())) return '—';
    return d.toLocaleString('zh-CN', { hour12: false });
  };

  const columns: Column<ProviderItem>[] = [
    {
      key: 'name',
      title: '模型名称',
      nowrap: true,
      render: (row) => (
        <span className="font-medium text-ink-900">{row.model || row.name}</span>
      ),
    },
    {
      key: 'providerType',
      title: '提供商',
      nowrap: true,
      render: (row) => providerLabel(row),
    },
    {
      key: 'defaultProvider',
      title: '当前模型',
      nowrap: true,
      render: (row) =>
        row.defaultProvider ? <Chip>当前</Chip> : <span className="text-ink-300">—</span>,
    },
    {
      key: 'apiKeyConfigured',
      title: '密钥状态',
      nowrap: true,
      render: (row) => (
        <StatusTag tone={row.apiKeyConfigured ? 'success' : 'neutral'} size="sm">
          {row.apiKeyConfigured ? '已设置' : '未设置'}
        </StatusTag>
      ),
    },
    {
      key: 'params',
      title: '生成参数',
      nowrap: true,
      render: (row) => (
        <span
          className="font-mono text-sm text-ink-500"
          title={`回复长度 ${row.maxTokens} / 风格 ${row.temperature} / 超时 ${row.timeoutSeconds}s`}
        >
          {row.maxTokens}·{row.temperature}·{row.timeoutSeconds}s
        </span>
      ),
    },
    {
      key: 'baseUrl',
      title: '接口地址',
      render: (row) => (
        <span className="block truncate font-mono text-sm text-ink-500" title={row.baseUrl}>
          {row.baseUrl}
        </span>
      ),
    },
    {
      key: 'updatedAt',
      title: '更新时间',
      nowrap: true,
      render: (row) => <span className="text-sm text-ink-500">{formatTime(row.updatedAt)}</span>,
    },
    {
      key: 'enabled',
      title: '状态',
      nowrap: true,
      align: 'right',
      render: (row) => (
        <StatusTag tone={row.enabled ? 'success' : 'neutral'} size="sm">
          {row.enabled ? '启用' : '停用'}
        </StatusTag>
      ),
    },
  ];

  return (
    <DataTable
      columns={columns}
      rows={rows}
      rowKey={(row) => String(row.id)}
      loading={loading}
      empty={empty}
      size="sm"
      onRowClick={onRowClick}
      selectedKey={selectedKey}
    />
  );
}
