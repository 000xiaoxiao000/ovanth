import type { FileItem } from '@/api';
import { Button } from '@/components/ui/Button';
import { Checkbox } from '@/components/ui/Checkbox';
import { DescriptionList, type DescriptionItem } from '@/components/ui/DescriptionList';
import { EmptyState } from '@/components/ui/EmptyState';
import { Field } from '@/components/ui/Field';
import { Input } from '@/components/ui/Input';
import { Textarea } from '@/components/ui/Textarea';
import { formatBytes, formatTime } from '@/lib/format';
import type { FileFormValue } from '@/services/fileService';

export type FileDetailPanelProps = {
  file: FileItem | null;
  form: FileFormValue;
  onChange: (patch: Partial<FileFormValue>) => void;
  onSubmit: () => void;
  saving?: boolean;
};

/**
 * 文件详情 + 编辑表单（显示名称 / 标签 / 文件说明 / 启用）。
 * 字段与原实现完全一致。
 */
export function FileDetailPanel({
  file,
  form,
  onChange,
  onSubmit,
  saving = false,
}: FileDetailPanelProps) {
  if (!file) {
    return <EmptyState title="选择一个文件查看和编辑" compact />;
  }

  const items: DescriptionItem[] = [
    {
      label: '文件编号',
      value: <code className="break-all font-mono text-sm text-ink-700">{file.fileId}</code>,
    },
    { label: '原始名称', value: file.originalName || '-' },
    { label: '显示名称', value: file.displayName || '-' },
    { label: '类型', value: file.contentType || '-' },
    { label: '大小', value: formatBytes(file.sizeBytes) },
    {
      label: 'SHA-256',
      value: file.checksumSha256 ? (
        <code className="break-all font-mono text-xs text-ink-500">{file.checksumSha256}</code>
      ) : (
        '-'
      ),
    },
    { label: '更新时间', value: formatTime(file.updatedAt || file.uploadedAt) },
  ];

  return (
    <div className="flex flex-col gap-4">
      <DescriptionList items={items} />

      <div className="flex flex-col gap-3">
        <Field label="显示名称">
          <Input
            value={form.displayName}
            placeholder="显示名称"
            onChange={(event) => onChange({ displayName: event.target.value })}
          />
        </Field>
        <Field label="标签">
          <Input
            value={form.tags}
            placeholder="标签"
            onChange={(event) => onChange({ tags: event.target.value })}
          />
        </Field>
        <Field label="文件说明">
          <Textarea
            value={form.description}
            placeholder="文件说明"
            rows={3}
            onChange={(event) => onChange({ description: event.target.value })}
          />
        </Field>
        <div className="flex flex-wrap items-center justify-between gap-3">
          <Checkbox
            label="启用"
            checked={form.enabled}
            onChange={(event) => onChange({ enabled: event.target.checked })}
          />
          <Button onClick={onSubmit} loading={saving}>
            保存修改
          </Button>
        </div>
      </div>
    </div>
  );
}
