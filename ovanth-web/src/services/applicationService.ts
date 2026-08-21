import { apiFetch } from '@/api';
import type { RequestCtx } from '@/services/types';

/** 业务线表单值（新增/编辑共用，后端按 applicationId upsert）。 */
export type ApplicationFormValue = {
  applicationId: string;
  name: string;
  description: string;
  owner: string;
  status: 'ACTIVE' | 'INACTIVE';
};

/** 业务线列表项：注册信息 + 调用统计（统计来自 ai_draft / token_usage 聚合）。 */
export type ApplicationSummary = {
  id: number;
  applicationId: string;
  name: string;
  owner: string;
  status: string;
  /** 是否已签发接入令牌（吊销后为 false）。 */
  tokenActive: boolean;
  total: number;
  success: number;
  failed: number;
  lastActive?: string | null;
  /** Token 消耗（来自 token_usage 聚合，未配置计价时为 0）。 */
  tokenPromptTokens: number;
  tokenCompletionTokens: number;
  tokenCostCent: number;
  /** 省 token 杠杆省下的量（来自 token_savings 聚合，ROI 量化）。 */
  savedPromptTokens: number;
  savedCompletionTokens: number;
  savedCostCent: number;
};

/** 省 token 杠杆 ROI 明细（按杠杆聚合：CACHE_HIT / MODEL_ROUTING / CONTEXT_TRIM）。 */
export type ApplicationSavingsTotal = {
  applicationId: string | null;
  lever: string | null;
  savedPromptTokens: number;
  savedCompletionTokens: number;
  savedCostCent: number;
  count: number;
};

/** 平台准入模式（STRICT / SANDBOX / PERMISSIVE）。 */
export type PlatformConfig = {
  accessMode: string;
};

/** 业务线详情：注册信息 + 令牌状态 + 使用情况 + Token 消耗。 */
export type ApplicationDetail = ApplicationSummary & {
  description?: string | null;
};

/** 业务线状态选项。 */
export const APPLICATION_STATUS_OPTIONS: { value: string; label: string }[] = [
  { value: 'ACTIVE', label: '启用' },
  { value: 'INACTIVE', label: '停用' },
];

/** 业务线列表。租户统一走 X-Tenant-Id 头。 */
export async function listApplications(ctx: RequestCtx): Promise<ApplicationSummary[]> {
  return apiFetch<ApplicationSummary[]>(ctx.apiBase, '/console/applications', {
    token: ctx.token,
    tenantId: ctx.tenantId,
  });
}

/** 新增或更新业务线元数据。首次注册时平台会签发令牌，响应中返回明文令牌（仅一次）。 */
export async function saveApplication(
  ctx: RequestCtx,
  form: ApplicationFormValue,
): Promise<SaveApplicationResult> {
  return apiFetch<SaveApplicationResult>(ctx.apiBase, '/console/applications', {
    method: 'POST',
    token: ctx.token,
    tenantId: ctx.tenantId,
    body: JSON.stringify(form),
  });
}

/** 业务线详情（含令牌状态）。 */
export async function getApplication(
  ctx: RequestCtx,
  applicationId: string,
): Promise<ApplicationDetail> {
  return apiFetch<ApplicationDetail>(
    ctx.apiBase,
    `/console/applications/${encodeURIComponent(applicationId)}`,
    { token: ctx.token, tenantId: ctx.tenantId },
  );
}

/** 停用业务线。 */
export async function deactivateApplication(
  ctx: RequestCtx,
  applicationId: string,
): Promise<void> {
  await apiFetch<void>(
    ctx.apiBase,
    `/console/applications/${encodeURIComponent(applicationId)}/deactivate`,
    { method: 'POST', token: ctx.token, tenantId: ctx.tenantId },
  );
}

/** 吊销业务线令牌：清空凭证，该业务线后续调用将被拒绝。 */
export async function revokeApplicationToken(
  ctx: RequestCtx,
  applicationId: string,
): Promise<void> {
  await apiFetch<void>(
    ctx.apiBase,
    `/console/applications/${encodeURIComponent(applicationId)}/revoke-token`,
    { method: 'POST', token: ctx.token, tenantId: ctx.tenantId },
  );
}

/** 重置业务线令牌：生成新令牌并恢复启用，返回明文令牌（仅一次）。 */
export async function rotateApplicationToken(
  ctx: RequestCtx,
  applicationId: string,
): Promise<{ token: string }> {
  return apiFetch<{ token: string }>(
    ctx.apiBase,
    `/console/applications/${encodeURIComponent(applicationId)}/rotate-token`,
    { method: 'POST', token: ctx.token, tenantId: ctx.tenantId },
  );
}

export type SaveApplicationResult = {
  applicationId: string;
  /** 首次注册时返回的明文令牌；更新已有记录时为 null。 */
  token: string | null;
};

/** 省 token 杠杆 ROI 总览（按杠杆聚合）。 */
export async function listApplicationSavings(
  ctx: RequestCtx,
): Promise<ApplicationSavingsTotal[]> {
  return apiFetch<ApplicationSavingsTotal[]>(
    ctx.apiBase,
    '/console/applications/savings',
    { token: ctx.token, tenantId: ctx.tenantId },
  );
}

/** 平台准入模式等公开配置。 */
export async function getPlatformConfig(ctx: RequestCtx): Promise<PlatformConfig> {
  return apiFetch<PlatformConfig>(ctx.apiBase, '/ai/config', {
    token: ctx.token,
    tenantId: ctx.tenantId,
  });
}
