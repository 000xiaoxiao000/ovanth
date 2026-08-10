import { FIELD_LABELS } from '@/constants/options';

export function formatTime(value?: string | null): string {
  if (!value) return '-';
  return value.replace('T', ' ').slice(0, 19);
}

export function formatBytes(value?: number | null): string {
  if (value == null) return '-';
  if (value < 1024) return `${value} B`;
  const units = ['KB', 'MB', 'GB', 'TB'];
  let size = value / 1024;
  let unit = 0;
  while (size >= 1024 && unit < units.length - 1) {
    size /= 1024;
    unit += 1;
  }
  return `${size.toFixed(size >= 10 ? 0 : 1)} ${units[unit]}`;
}

/** 把接口返回的英文字段名替换成中文可读标签（递归） */
export function friendlyData(value: unknown): unknown {
  if (Array.isArray(value)) {
    return value.map(friendlyData);
  }
  if (value && typeof value === 'object') {
    return Object.fromEntries(
      Object.entries(value as Record<string, unknown>).map(([key, item]) => [
        FIELD_LABELS[key] || key,
        friendlyData(item),
      ]),
    );
  }
  return value;
}

/** 美化输出：字符串优先尝试 JSON 解析，失败则原样返回 */
export function pretty(value: unknown): string {
  if (value == null || value === '') return '-';
  if (typeof value === 'string') {
    try {
      return JSON.stringify(friendlyData(JSON.parse(value)), null, 2);
    } catch {
      return value;
    }
  }
  return JSON.stringify(friendlyData(value), null, 2);
}

export function optionLabel(
  options: Array<{ value: string; label: string }>,
  value?: string | null,
): string {
  if (!value) return '默认';
  return options.find((item) => item.value === value)?.label || value;
}

export function numberOptionLabel(
  options: Array<{ value: number; label: string }>,
  value?: number | null,
): string {
  if (value == null) return '-';
  return options.find((item) => item.value === value)?.label || String(value);
}

/** 把技术性异常转换成用户能看懂的中文提示（6 条映射，行为与原实现一致） */
export function friendlyError(error: unknown): string {
  const text = String(error).replace(/^Error:\s*/, '');
  if (text.includes('Failed to fetch')) return '连接不到平台服务，请确认服务已经启动';
  if (text.includes('HTTP 401') || text.includes('Unauthorized')) return '控制口令不正确';
  if (text.includes('HTTP 403') || text.includes('Forbidden')) return '控制口令不匹配';
  if (text.includes('HTTP 409')) return '控制口令已经存在';
  if (text.includes('HTTP 404') || text.includes('Not Found')) return '没有找到对应内容';
  if (text.includes('HTTP 500')) return '平台服务暂时异常，请稍后再试';
  return text || '操作失败';
}
