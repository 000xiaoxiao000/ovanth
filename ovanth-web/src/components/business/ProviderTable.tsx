import type { ProviderItem } from '@/api';
import { Chip } from '@/components/ui/Chip';
import { DataTable, type Column } from '@/components/ui/DataTable';
import { StatusTag } from '@/components/ui/StatusTag';
import { MODEL_PRESETS, MODEL_PROVIDER_OPTIONS } from '@/constants/options';
import { optionLabel } from '@/lib/format';

export type ProviderTableProps = {
  rows: ProviderItem[];
  loading?: boolean;
  empty?: string;
};

/** 模型列表表格。 */
export function ProviderTable({
  rows,
  loading = false,
  empty = '当前空间尚未设置模型',
}: ProviderTableProps) {
  const columns: Column<ProviderItem>[] = [
    {
      key: 'name',
      title: '名称',
      nowrap: true,
      render: (row) => (
        <span className="flex items-center gap-1.5">
          <span className="font-medium text-ink-900">{row.name}</span>
          {row.defaultProvider ? <Chip>当前</Chip> : null}
        </span>
      ),
    },
    {
      key: 'providerType',
      title: '类型',
      nowrap: true,
      render: (row) => optionLabel(MODEL_PROVIDER_OPTIONS, row.providerType),
    },
    {
      key: 'model',
      title: '模型',
      nowrap: true,
      render: (row) => optionLabel(MODEL_PRESETS, row.model),
    },
    {
      key: 'baseUrl',
      title: '地址',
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
    />
  );
}
