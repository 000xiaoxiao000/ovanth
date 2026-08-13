import { apiFetch, type TaskDetail, type TaskItem } from '@/api';
import type { RequestCtx } from '@/services/types';

/**
 * 任务列表。
 * 原实现：apiFetch(apiBase, `/console/tasks?${query}`, { token, tenantId })
 */
export async function listTasks(
  ctx: RequestCtx,
  status: string = '',
  limit: number = 200,
): Promise<TaskItem[]> {
  const query = new URLSearchParams();
  if (status) query.set('status', status);
  query.set('limit', String(limit));
  return apiFetch<TaskItem[]>(ctx.apiBase, `/console/tasks?${query.toString()}`, {
    token: ctx.token,
    tenantId: ctx.tenantId,
  });
}

/**
 * 任务详情。
 * 原实现：apiFetch(apiBase, `/console/tasks/${taskId}`, { token, tenantId })（未做 encode，照抄）
 */
export async function getTask(ctx: RequestCtx, taskId: string): Promise<TaskDetail> {
  return apiFetch<TaskDetail>(ctx.apiBase, `/console/tasks/${taskId}`, {
    token: ctx.token,
    tenantId: ctx.tenantId,
  });
}

/**
 * 人工确认（通过 / 驳回）。
 * 原实现：POST `/console/tasks/${taskId}/confirm` body {confirmed}，带 token + tenantId 头
 */
export async function confirmTask(
  ctx: RequestCtx,
  taskId: string,
  confirmed: boolean,
): Promise<void> {
  await apiFetch<void>(ctx.apiBase, `/console/tasks/${taskId}/confirm`, {
    method: 'POST',
    body: JSON.stringify({ confirmed }),
    token: ctx.token,
    tenantId: ctx.tenantId,
  });
}

/**
 * 按状态批量确认（DONE → CONFIRMED 等），仅作用于当前租户，返回更新的行数。
 */
export async function confirmBatchByStatus(
  ctx: RequestCtx,
  currentStatus: string,
  newStatus: string,
): Promise<{ currentStatus: string; newStatus: string; updated: number }> {
  return apiFetch<{ currentStatus: string; newStatus: string; updated: number }>(
    ctx.apiBase,
    `/console/tasks/confirm-batch-by-status`,
    {
      method: 'POST',
      body: JSON.stringify({ currentStatus, newStatus }),
      token: ctx.token,
      tenantId: ctx.tenantId,
    },
  );
}

/**
 * 会话任务列表。
 * 原实现：GET `/console/sessions/${sessionId}/tasks?limit=50`，带 token + tenantId 头
 */
export async function listSessionTasks(
  ctx: RequestCtx,
  sessionId: string,
  limit: number = 50,
): Promise<TaskItem[]> {
  return apiFetch<TaskItem[]>(ctx.apiBase, `/console/sessions/${sessionId}/tasks?limit=${limit}`, {
    token: ctx.token,
    tenantId: ctx.tenantId,
  });
}
