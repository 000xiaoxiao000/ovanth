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

  const columns: Column<ProviderItem>[] = [
    {
      key: 'name',
      title: '模型名称',
      nowrap: true,
      render: (row) => (
        <span className="flex items-center gap-1.5">
          <span className="font-medium text-ink-900">{row.model || row.name}</span>
          {row.defaultProvider ? <Chip>当前</Chip> : null}
        </span>
      ),
    },
    {
      key: 'providerType',
      title: '提供商',
      nowrap: true,
      render: (row) => providerLabel(row),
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
