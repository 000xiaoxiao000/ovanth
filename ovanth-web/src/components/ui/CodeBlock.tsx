import { useCallback, useEffect, useRef, useState } from 'react';
import { cn } from '@/lib/cn';
import { CheckIcon, CopyIcon } from '@/components/ui/icons';

export type CodeBlockProps = {
  /** 已格式化好的文本内容 */
  content: string;
  /** 最大高度（px），超出后内部滚动 */
  maxHeight?: number;
  /** 是否显示右上角复制按钮 */
  copyable?: boolean;
  className?: string;
};

/**
 * 只读代码 / JSON 展示块，等价原实现中的 <pre>。
 */
export function CodeBlock({
  content,
  maxHeight = 320,
  copyable = true,
  className,
}: CodeBlockProps) {
  const [copied, setCopied] = useState<boolean>(false);
  const timerRef = useRef<number | null>(null);

  useEffect(() => {
    return () => {
      if (timerRef.current !== null) {
        window.clearTimeout(timerRef.current);
      }
    };
  }, []);

  const handleCopy = useCallback(async () => {
    try {
      if (navigator.clipboard && window.isSecureContext) {
        await navigator.clipboard.writeText(content);
      } else {
        const holder = document.createElement('textarea');
        holder.value = content;
        holder.style.position = 'fixed';
        holder.style.opacity = '0';
        document.body.appendChild(holder);
        holder.select();
        document.execCommand('copy');
        holder.remove();
      }
      setCopied(true);
      if (timerRef.current !== null) {
        window.clearTimeout(timerRef.current);
      }
      timerRef.current = window.setTimeout(() => setCopied(false), 1600);
    } catch {
      setCopied(false);
    }
  }, [content]);

  return (
    <div className={cn('group relative', className)}>
      {copyable ? (
        <button
          type="button"
          onClick={handleCopy}
          aria-label="复制内容"
          className="absolute right-2 top-2 z-10 hidden rounded-sm border border-line bg-surface p-1.5 text-ink-500 shadow-xs transition hover:text-ink-900 group-hover:block"
        >
          {copied ? <CheckIcon size={14} className="text-success" /> : <CopyIcon size={14} />}
        </button>
      ) : null}
      <pre
        className="overflow-auto rounded border border-line bg-subtle px-3.5 py-3 font-mono text-sm leading-5 text-ink-700 whitespace-pre-wrap break-all"
        style={{ maxHeight }}
      >
        {content}
      </pre>
    </div>
  );
}
