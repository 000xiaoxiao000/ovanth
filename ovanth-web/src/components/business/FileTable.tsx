import type { FileItem } from '@/api';
import { Button } from '@/components/ui/Button';
import { DataTable, type Column } from '@/components/ui/DataTable';
import { StatusTag } from '@/components/ui/StatusTag';
import { formatBytes, formatTime } from '@/lib/format';

export type FileTableProps = {
  rows: FileItem[];
  loading?: boolean;
  selectedFileId?: string;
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
  importing = false,
  onEdit,
  onImport,
  onDownload,
  onDelete,
  empty = '当前空间还没有文件',
}: FileTableProps) {
  const columns: Column<FileItem>[] = [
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
          <Button
            size="sm"
            variant="ghost"
            onClick={(event) => {
              event.stopPropagation();
              onEdit(row.fileId);
            }}
          >
            编辑
          </Button>
          <Button
            size="sm"
            variant="ghost"
            disabled={importing}
            onClick={(event) => {
              event.stopPropagation();
              onImport(row);
            }}
          >
            {importing ? '解析中' : '导入能力'}
          </Button>
          <Button
            size="sm"
            variant="success"
            onClick={(event) => {
              event.stopPropagation();
              onDownload(row);
            }}
          >
            下载
          </Button>
          <Button
            size="sm"
            variant="danger"
            onClick={(event) => {
              event.stopPropagation();
              onDelete(row);
            }}
          >
            删除
          </Button>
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
    />
  );
}
