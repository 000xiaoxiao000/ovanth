import type { FileItem } from '@/api';
import { Checkbox } from '@/components/ui/Checkbox';
import { DataTable, type Column } from '@/components/ui/DataTable';
import { IconButton } from '@/components/ui/IconButton';
import { StatusTag } from '@/components/ui/StatusTag';
import { DownloadIcon, EditIcon, SparklesIcon, TrashIcon } from '@/components/ui/icons';
import { formatBytes, formatTime } from '@/lib/format';

export type FileTableProps = {
  rows: FileItem[];
  loading?: boolean;
  selectedFileId?: string;
  /** 多选模式：勾选要批量导入的文件，传空集合表示全不选 */
  batchSelection?: Set<string>;
  onToggleBatch?: (fileId: string, checked: boolean) => void;
  /** 全选/全不选当前页 */
  onToggleSelectAll?: (checked: boolean) => void;
  /** 全选列的初始 indeterminate 状态 */
  selectAllIndeterminate?: boolean;
  importing?: boolean;
  onEdit: (fileId: string) => void;
  onImport: (file: FileItem) => void;
  onDownload: (file: FileItem) => void;
  onDelete: (file: FileItem) => void;
  empty?: string;
};

/** 文件列表表格，操作与原实现一致（编辑 / 导入能力 / 下载 / 删除）。 */
export function FileTable({
  rows,
  loading = false,
  selectedFileId,
  batchSelection,
  onToggleBatch,
  onToggleSelectAll,
  selectAllIndeterminate = false,
  importing = false,
  onEdit,
  onImport,
  onDownload,
  onDelete,
  empty = '当前空间还没有文件',
}: FileTableProps) {
  const showBatch = batchSelection !== undefined;
  const allChecked = showBatch && rows.length > 0 && rows.every((row) => batchSelection.has(row.fileId));

  const columns: Column<FileItem>[] = [
    ...(showBatch
      ? [
          {
            key: 'select',
            title: (
              <Checkbox
                checked={allChecked}
                indeterminate={!allChecked && selectAllIndeterminate}
                onChange={(event) => onToggleSelectAll?.(event.target.checked)}
              />
            ),
            width: 44,
            nowrap: true,
            render: (row: FileItem) => (
              <Checkbox
                checked={batchSelection.has(row.fileId)}
                onChange={(event) => onToggleBatch?.(row.fileId, event.target.checked)}
                onClick={(event) => event.stopPropagation()}
              />
            ),
          } satisfies Column<FileItem>,
        ]
      : ([] as Column<FileItem>[])),
    {
      key: 'name',
      title: '名称',
      render: (row) => (
        <div className="min-w-0">
          <code className="block truncate font-mono text-sm text-ink-900" title={row.displayName}>
            {row.displayName}
          </code>
          <span className="block truncate text-xs text-ink-400" title={row.originalName}>
            {row.originalName}
          </span>
        </div>
      ),
    },
    {
      key: 'sizeBytes',
      title: '大小',
      nowrap: true,
      render: (row) => formatBytes(row.sizeBytes),
    },
    {
      key: 'enabled',
      title: '状态',
      nowrap: true,
      render: (row) => (
        <StatusTag tone={row.enabled ? 'success' : 'neutral'} size="sm">
          {row.enabled ? '启用' : '停用'}
        </StatusTag>
      ),
    },
    {
      key: 'updatedAt',
      title: '更新时间',
      nowrap: true,
      render: (row) => formatTime(row.updatedAt || row.uploadedAt),
    },
    {
      key: 'actions',
      title: '操作',
      align: 'right',
      nowrap: true,
      render: (row) => (
        <div className="flex items-center justify-end gap-1.5">
          <IconButton
            size="sm"
            icon={<EditIcon size={14} />}
            label="编辑文件"
            variant="ghost"
            onClick={(event) => {
              event.stopPropagation();
              onEdit(row.fileId);
            }}
          />
          <IconButton
            size="sm"
            icon={<SparklesIcon size={14} />}
            label={importing ? '解析中' : '导入能力'}
            variant="ghost"
            disabled={importing}
            onClick={(event) => {
              event.stopPropagation();
              onImport(row);
            }}
          />
          <IconButton
            size="sm"
            icon={<DownloadIcon size={14} />}
            label="下载文件"
            variant="ghost"
            className="text-success hover:bg-success-soft hover:text-success"
            onClick={(event) => {
              event.stopPropagation();
              onDownload(row);
            }}
          />
          <IconButton
            size="sm"
            icon={<TrashIcon size={14} />}
            label="删除文件"
            variant="ghost"
            className="text-danger hover:bg-danger-soft hover:text-danger"
            onClick={(event) => {
              event.stopPropagation();
              onDelete(row);
            }}
          />
        </div>
      ),
    },
  ];

  return (
    <DataTable
      columns={columns}
      rows={rows}
      rowKey={(row) => row.fileId}
      selectedKey={selectedFileId}
      onRowClick={(row) => onEdit(row.fileId)}
      loading={loading}
      empty={empty}
      size="sm"
      stickyHeader
      maxHeight={430}
    />
  );
}
