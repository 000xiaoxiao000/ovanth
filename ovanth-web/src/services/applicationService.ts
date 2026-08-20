import { apiFetch, type ProviderItem } from '@/api';
import type { RequestCtx } from '@/services/types';

/** 业务线表单值（新增/编辑共用，后端按 applicationId upsert）。 */
export type ApplicationFormValue = {
  applicationId: string;
  name: string;
  description: string;
  owner: string;
  status: 'ACTIVE' | 'INACTIVE';
};

/** 业务线列表项：注册信息 + 调用统计（统计来自 ai_draft 聚合）。 */
export type ApplicationSummary = {
  id: number;
  applicationId: string;
  name: string;
  owner: string;
  status: string;
  total: number;
  success: number;
  failed: number;
  lastActive?: string | null;
};

/** 业务线详情：在列表项基础上补充描述与「租户可用模型列表」（阶段1模型粒度近似）。 */
export type ApplicationDetail = ApplicationSummary & {
  description?: string | null;
  availableModels: ProviderItem[];
};

/** 从 ai_draft 自动发现的未注册业务线候选。 */
export type DiscoverCandidate = {
  applicationId: string;
  total: number;
  lastActive?: string | null;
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

/** 发现尚未注册的业务线：从已有调用记录（ai_draft）中自动识别。 */
export async function discoverApplications(ctx: RequestCtx): Promise<DiscoverCandidate[]> {
  return apiFetch<DiscoverCandidate[]>(ctx.apiBase, '/console/applications/discover', {
    token: ctx.token,
    tenantId: ctx.tenantId,
  });
}

/** 新增或更新业务线（upsert 语义）。带 token + tenantId 头。 */
export async function saveApplication(
  ctx: RequestCtx,
  form: ApplicationFormValue,
): Promise<void> {
  await apiFetch<void>(ctx.apiBase, '/console/applications', {
    method: 'POST',
    token: ctx.token,
    tenantId: ctx.tenantId,
    body: JSON.stringify(form),
  });
}

/** 业务线详情（含租户可用模型列表）。 */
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
