import { useMemo } from 'react';
import {
  useListViewContext,
  type ListTabKey,
  type ListViewState,
} from '@/context/ListViewContext';
import { matchesSearch, pageSlice } from '@/lib/list';

export type UseListViewResult<T> = {
  state: ListViewState;
  setState: (patch: Partial<ListViewState>) => void;
  filtered: T[];
  items: T[];
  total: number;
  pageCount: number;
  currentPage: number;
  start: number;
  end: number;
};

/**
 * 列表搜索 + 分页（纯前端，与原实现的 xxxView useMemo 等价）。
 * @param key          列表标识（状态存在全局 ListViewContext，跨页不丢）
 * @param rows         原始数据
 * @param searchFields 每行参与搜索的字段集合
 */
export function useListView<T>(
  key: ListTabKey,
  rows: T[],
  searchFields: (row: T) => Array<unknown>,
): UseListViewResult<T> {
  const { views, update } = useListViewContext();
  const state = views[key];

  const filtered = useMemo(
    () => rows.filter((row) => matchesSearch(searchFields(row), state.search)),
    // searchFields 每次渲染都是新函数，故不入依赖；行为等价原实现
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [rows, state.search],
  );

  const page = useMemo(
    () => pageSlice(filtered, state.page, state.pageSize),
    [filtered, state.page, state.pageSize],
  );

  const setState = useMemo(
    () => (patch: Partial<ListViewState>) => update(key, patch),
    [update, key],
  );

  return {
    state,
    setState,
    filtered,
    items: page.items,
    total: filtered.length,
    pageCount: page.pageCount,
    currentPage: page.currentPage,
    start: page.start,
    end: page.end,
  };
}
