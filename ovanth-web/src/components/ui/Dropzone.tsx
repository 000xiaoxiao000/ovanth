import { useCallback, useRef, useState, type DragEvent, type ReactNode } from 'react';
import { cn } from '@/lib/cn';
import { UploadIcon } from '@/components/ui/icons';

export type DropzoneProps = {
  /** 选中或拖入文件后的回调 */
  onFiles: (files: FileList | File[]) => void;
  title?: string;
  hint?: string;
  /** 是否允许多选 */
  multiple?: boolean;
  disabled?: boolean;
  /**
   * 额外操作按钮，渲染在提示文案下方。
   * 传函数时可拿到 openPicker，用于自定义「选择文件」按钮。
   */
  actions?: ReactNode | ((openPicker: () => void) => ReactNode);
  className?: string;
};

/**
 * 文件拖拽上传区域。
 * ⚠️ 与原实现一致：input 触发上传后必须清空 value，保证同名文件可再次选择。
 */
export function Dropzone({
  onFiles,
  title = '拖动文件到这里',
  hint = '支持多文件上传',
  multiple = true,
  disabled = false,
  actions,
  className,
}: DropzoneProps) {
  const inputRef = useRef<HTMLInputElement | null>(null);
  const [dragActive, setDragActive] = useState<boolean>(false);

  const handleDragOver = useCallback(
    (event: DragEvent<HTMLDivElement>) => {
      event.preventDefault();
      if (disabled) return;
      setDragActive(true);
    },
    [disabled],
  );

  const handleDragLeave = useCallback(() => {
    setDragActive(false);
  }, []);

  const handleDrop = useCallback(
    (event: DragEvent<HTMLDivElement>) => {
      event.preventDefault();
      setDragActive(false);
      if (disabled) return;
      onFiles(event.dataTransfer.files);
    },
    [disabled, onFiles],
  );

  const openPicker = useCallback(() => {
    if (disabled) return;
    inputRef.current?.click();
  }, [disabled]);

  return (
    <div
      onDragOver={handleDragOver}
      onDragLeave={handleDragLeave}
      onDrop={handleDrop}
      className={cn(
        'flex flex-col items-center justify-center rounded-lg border border-dashed px-4 py-7 text-center transition',
        dragActive ? 'border-brand-500 bg-brand-50' : 'border-line-strong bg-subtle',
        disabled && 'cursor-not-allowed opacity-60',
        className,
      )}
    >
      <span
        className={cn(
          'mb-2.5 flex h-9 w-9 items-center justify-center rounded-full',
          dragActive ? 'bg-brand-100 text-brand-600' : 'bg-muted text-ink-400',
        )}
      >
        <UploadIcon size={18} />
      </span>
      <button
        type="button"
        onClick={openPicker}
        disabled={disabled}
        className="text-base font-medium text-ink-900 underline-offset-2 transition hover:text-brand-600 hover:underline disabled:cursor-not-allowed"
      >
        {title}
      </button>
      <span className="mt-1 text-sm text-ink-500">{hint}</span>
      {actions ? (
        <div className="mt-3.5 flex flex-wrap items-center justify-center gap-2">
          {typeof actions === 'function' ? actions(openPicker) : actions}
        </div>
      ) : null}
      <input
        ref={inputRef}
        type="file"
        multiple={multiple}
        hidden
        onChange={(event) => {
          if (event.target.files && event.target.files.length) {
            onFiles(event.target.files);
          }
          // 与原实现一致：清空 value，允许重复选择同一文件
          event.currentTarget.value = '';
        }}
      />
    </div>
  );
}
