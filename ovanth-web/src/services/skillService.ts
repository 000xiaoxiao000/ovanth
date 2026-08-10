import {
  apiFetch,
  type BindingItem,
  type CapabilitySummary,
  type CapabilityVersionSummary,
  type SkillResolveResponse,
} from '@/api';
import type { RequestCtx } from '@/services/types';

export type SkillFormValue = {
  skillKey: string;
  skillName: string;
  skillType: string;
  version: string;
  description: string;
  instruction: string;
  toolPolicy: string;
  flowConfig: string;
  enabled: boolean;
  defaultSkill: boolean;
};

export type BindingFormValue = {
  applicationId: string;
  intent: string;
  skillKey: string;
  bindConfig: string;
  enabled: boolean;
  priority: number;
};

export type SkillResolveForm = {
  applicationId: string;
  intent: string;
  skillKey: string;
  skillVersion: string;
};

/**
 * 能力主档列表（重构后 /api/console/capabilities）。
 * 租户统一走 X-Tenant-Id 头（P8：不再使用 ?tenantId=）。
 */
export async function listSkills(ctx: RequestCtx): Promise<CapabilitySummary[]> {
  return apiFetch<CapabilitySummary[]>(ctx.apiBase, '/console/capabilities', {
    token: ctx.token,
    tenantId: ctx.tenantId,
  });
}

/** 能力版本列表。 */
export async function listSkillVersions(
  ctx: RequestCtx,
  skillKey: string,
): Promise<CapabilityVersionSummary[]> {
  return apiFetch<CapabilityVersionSummary[]>(
    ctx.apiBase,
    `/console/capabilities/${encodeURIComponent(skillKey)}/versions`,
    { token: ctx.token, tenantId: ctx.tenantId },
  );
}

/** 保存能力：先建/更新主档，再保存版本（defaultSkill=true 表示保存后直接发布）。 */
export async function saveSkill(ctx: RequestCtx, form: SkillFormValue): Promise<void> {
  await apiFetch<void>(ctx.apiBase, '/console/capabilities', {
    method: 'POST',
    token: ctx.token,
    tenantId: ctx.tenantId,
    body: JSON.stringify({
      skillKey: form.skillKey,
      skillName: form.skillName,
      skillType: form.skillType,
      description: form.description || null,
      enabled: form.enabled,
    }),
  });
  await apiFetch<void>(
    ctx.apiBase,
    `/console/capabilities/${encodeURIComponent(form.skillKey)}/versions`,
    {
      method: 'POST',
      token: ctx.token,
      tenantId: ctx.tenantId,
      body: JSON.stringify({
        version: form.version,
        instruction: form.instruction || null,
        toolPolicy: form.toolPolicy || null,
        flowConfig: form.flowConfig || null,
        changeNote: null,
        publish: Boolean(form.defaultSkill),
      }),
    },
  );
}

/** 发布版本（设为当前）。 */
export async function publishSkill(
  ctx: RequestCtx,
  skillKey: string,
  version: string,
): Promise<void> {
  await apiFetch<void>(
    ctx.apiBase,
    `/console/capabilities/${encodeURIComponent(skillKey)}/publish`,
    {
      method: 'POST',
      token: ctx.token,
      tenantId: ctx.tenantId,
      body: JSON.stringify({ version }),
    },
  );
}

/** 能力级启停（P11：enabled 是能力级开关，version 参数保留仅为兼容调用方）。 */
export async function setSkillEnabled(
  ctx: RequestCtx,
  skillKey: string,
  _version: string,
  enabled: boolean,
): Promise<void> {
  await apiFetch<void>(
    ctx.apiBase,
    `/console/capabilities/${encodeURIComponent(skillKey)}/enabled`,
    {
      method: 'PUT',
      token: ctx.token,
      tenantId: ctx.tenantId,
      body: JSON.stringify({ enabled }),
    },
  );
}

/** 归档版本（新模型版本不可物理删除，归档等价）。 */
export async function deleteSkillVersion(
  ctx: RequestCtx,
  skillKey: string,
  version: string,
): Promise<void> {
  await apiFetch<void>(
    ctx.apiBase,
    `/console/capabilities/${encodeURIComponent(skillKey)}/archive`,
    {
      method: 'POST',
      token: ctx.token,
      tenantId: ctx.tenantId,
      body: JSON.stringify({ version }),
    },
  );
}

/** 删除整个能力（版本由 FK CASCADE 清理）。 */
export async function deleteCapability(ctx: RequestCtx, skillKey: string): Promise<void> {
  await apiFetch<void>(
    ctx.apiBase,
    `/console/capabilities/${encodeURIComponent(skillKey)}`,
    {
      method: 'DELETE',
      token: ctx.token,
      tenantId: ctx.tenantId,
    },
  );
}

/** 业务接入列表。 */
export async function listBindings(
  ctx: RequestCtx,
  applicationId: string,
): Promise<BindingItem[]> {
  return apiFetch<BindingItem[]>(
    ctx.apiBase,
    `/console/capability-bindings?applicationId=${encodeURIComponent(applicationId)}`,
    { token: ctx.token, tenantId: ctx.tenantId },
  );
}

/** 保存业务接入。 */
export async function saveBinding(ctx: RequestCtx, form: BindingFormValue): Promise<void> {
  await apiFetch<void>(ctx.apiBase, '/console/capability-bindings', {
    method: 'POST',
    token: ctx.token,
    tenantId: ctx.tenantId,
    body: JSON.stringify({
      applicationId: form.applicationId,
      intent: form.intent || '',
      skillKey: form.skillKey,
      enabled: form.enabled,
      priority: form.priority,
      bindConfig: form.bindConfig || null,
    }),
  });
}

/** 能力匹配（只读，租户头仍生效）。 */
export async function resolveSkill(
  ctx: RequestCtx,
  form: SkillResolveForm,
): Promise<SkillResolveResponse> {
  const query = new URLSearchParams({ applicationId: form.applicationId });
  if (form.intent) query.set('intent', form.intent);
  if (form.skillKey) query.set('skillKey', form.skillKey);
  if (form.skillVersion) query.set('skillVersion', form.skillVersion);
  return apiFetch<SkillResolveResponse>(ctx.apiBase, `/ai/capabilities/resolve?${query.toString()}`, {
    tenantId: ctx.tenantId,
  });
}
