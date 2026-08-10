import { Button } from '@/components/ui/Button';
import { Dropzone } from '@/components/ui/Dropzone';
import { RefreshIcon } from '@/components/ui/icons';

export type FileUploaderProps = {
  /** 选择或拖入文件后触发上传 */
  onUpload: (files: FileList | File[]) => void;
  /** 手动刷新文件列表 */
  onRefresh: () => void;
  uploading?: boolean;
};

/**
 * 上传区域：拖拽 + 「选择文件」+「刷新列表」，与原实现的 dropzone 一一对应。
 */
export function FileUploader({ onUpload, onRefresh, uploading = false }: FileUploaderProps) {
  return (
    <Dropzone
      onFiles={onUpload}
      title="拖动文件到这里"
      hint="支持多文件上传"
      multiple
      actions={(openPicker) => (
        <>
          <Button size="sm" onClick={openPicker} loading={uploading}>
            选择文件
          </Button>
          <Button
            size="sm"
            variant="secondary"
            icon={<RefreshIcon size={14} />}
            onClick={onRefresh}
          >
            刷新列表
          </Button>
        </>
      )}
    />
  );
}
