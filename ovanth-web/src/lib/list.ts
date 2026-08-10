export type PageSliceResult<T> = {
  items: T[];
  pageCount: number;
  currentPage: number;
  start: number;
  end: number;
};

export function matchesSearch(values: Array<unknown>, search: string): boolean {
  const query = search.trim().toLowerCase();
  if (!query) return true;
  return values.some((value) => String(value ?? '').toLowerCase().includes(query));
}

export function pageSlice<T>(items: T[], page: number, pageSize: number): PageSliceResult<T> {
  const safePageSize = Math.max(pageSize, 1);
  const pageCount = Math.max(1, Math.ceil(items.length / safePageSize));
  const currentPage = Math.min(Math.max(page, 1), pageCount);
  const start = (currentPage - 1) * safePageSize;
  return {
    items: items.slice(start, start + safePageSize),
    pageCount,
    currentPage,
    start,
    end: Math.min(start + safePageSize, items.length),
  };
}
