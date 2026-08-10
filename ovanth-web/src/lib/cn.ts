export type ClassValue = string | number | false | null | undefined | ClassValue[];

/**
 * 轻量 class 合并工具（替代 clsx，零依赖）。
 * 支持字符串、数字、嵌套数组与假值过滤。
 */
export function cn(...args: ClassValue[]): string {
  const out: string[] = [];
  for (const arg of args) {
    if (!arg && arg !== 0) continue;
    if (Array.isArray(arg)) {
      const nested = cn(...arg);
      if (nested) out.push(nested);
    } else {
      out.push(String(arg));
    }
  }
  return out.join(' ');
}
