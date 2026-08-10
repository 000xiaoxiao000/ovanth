import { apiFetch, type BindingItem, type SkillItem, type SkillResolveResponse } from '@/api';
import type { RequestCtx } from '@/services/types';

export type SkillFormValue = {
  skillKey: string;
  skillName: string;
  skillType: string;
  version: string;
  description: string;
  instruction: string;
  toolPolicy: string;
  enabled: boolean;
  defaultSkill: boolean;
};

export type BindingFormValue = {
  applicationId: string;
  intent: string;
  skillKey: string;
  bindConfig: string;
  enabled: boolean;
  defaultBinding: boolean;
};

export type SkillResolveForm = {
  applicationId: string;
  intent: string;
  skillKey: string;
  skillVersion: string;
};

/**
 * 能力列表。
 * ⚠️ 原实现只传 token（**不带 X-Tenant-Id 头**），tenantId 走 query，照抄不做统一优化。
 */
export async function listSkills(ctx: RequestCtx): Promise<SkillItem[]> {
  return apiFetch<SkillItem[]>(
    ctx.apiBase,
    `/console/skills?tenantId=${encodeURIComponent(ctx.tenantId)}`,
    { token: ctx.token },
  );
}

/**
 * 能力版本列表。
 * ⚠️ 原实现只传 token（**不带 X-Tenant-Id 头**）。
 */
export async function listSkillVersions(ctx: RequestCtx, skillKey: string): Promise<SkillItem[]> {
  return apiFetch<SkillItem[]>(
    ctx.apiBase,
    `/console/skills/${encodeURIComponent(skillKey)}/versions?tenantId=${encodeURIComponent(ctx.tenantId)}`,
    { token: ctx.token },
  );
}

/**
 * 保存能力。
 * ⚠️ body 需附加 `publishedAt: null`（原 App.tsx L724）。带 token + tenantId 头。
 */
export async function saveSkill(ctx: RequestCtx, form: SkillFormValue): Promise<void> {
  await apiFetch<void>(
    ctx.apiBase,
    `/console/skills?tenantId=${encodeURIComponent(ctx.tenantId)}`,
    {
      method: 'POST',
      token: ctx.token,
      tenantId: ctx.tenantId,
      body: JSON.stringify({
        ...form,
        publishedAt: null,
      }),
    },
  );
}

/** 设为当前版本。带 token + tenantId 头。 */
export async function publishSkill(
  ctx: RequestCtx,
  skillKey: string,
  version: string,
): Promise<void> {
  await apiFetch<void>(
    ctx.apiBase,
    `/console/skills/${encodeURIComponent(skillKey)}/publish?tenantId=${encodeURIComponent(ctx.tenantId)}`,
    {
      method: 'POST',
      token: ctx.token,
      tenantId: ctx.tenantId,
      body: JSON.stringify({ version }),
    },
  );
}

/** 启用 / 停用某个能力版本。带 token + tenantId 头。 */
export async function setSkillEnabled(
  ctx: RequestCtx,
  skillKey: string,
  version: string,
  enabled: boolean,
): Promise<void> {
  await apiFetch<void>(
    ctx.apiBase,
    `/console/skills/${encodeURIComponent(skillKey)}/versions/${encodeURIComponent(version)}/enabled?tenantId=${encodeURIComponent(ctx.tenantId)}`,
    {
      method: 'PUT',
      token: ctx.token,
      tenantId: ctx.tenantId,
      body: JSON.stringify({ enabled }),
    },
  );
}

/** 删除能力版本。带 token + tenantId 头。 */
export async function deleteSkillVersion(
  ctx: RequestCtx,
  skillKey: string,
  version: string,
): Promise<void> {
  await apiFetch<void>(
    ctx.apiBase,
    `/console/skills/${encodeURIComponent(skillKey)}/versions/${encodeURIComponent(version)}?tenantId=${encodeURIComponent(ctx.tenantId)}`,
    {
      method: 'DELETE',
      token: ctx.token,
      tenantId: ctx.tenantId,
    },
  );
}

/**
 * 业务接入列表。
 * ⚠️ 原实现只传 token（**不带 X-Tenant-Id 头**）。
 */
export async function listBindings(
  ctx: RequestCtx,
  applicationId: string,
): Promise<BindingItem[]> {
  return apiFetch<BindingItem[]>(
    ctx.apiBase,
    `/console/skill-bindings?tenantId=${encodeURIComponent(ctx.tenantId)}&applicationId=${encodeURIComponent(applicationId)}`,
    { token: ctx.token },
  );
}

/** 保存业务接入。带 token + tenantId 头。 */
export async function saveBinding(ctx: RequestCtx, form: BindingFormValue): Promise<void> {
  await apiFetch<void>(
    ctx.apiBase,
    `/console/skill-bindings?tenantId=${encodeURIComponent(ctx.tenantId)}`,
    {
      method: 'POST',
      token: ctx.token,
      tenantId: ctx.tenantId,
      body: JSON.stringify(form),
    },
  );
}

/**
 * 能力匹配。
 * ⚠️ 原实现 **完全不传 token、也不传 tenant 头**，只用 query，照抄。
 */
export async function resolveSkill(
  ctx: RequestCtx,
  form: SkillResolveForm,
): Promise<SkillResolveResponse> {
  const query = new URLSearchParams({ applicationId: form.applicationId });
  if (form.intent) query.set('intent', form.intent);
  if (form.skillKey) query.set('skillKey', form.skillKey);
  if (form.skillVersion) query.set('skillVersion', form.skillVersion);
  query.set('tenantId', ctx.tenantId);
  return apiFetch<SkillResolveResponse>(ctx.apiBase, `/ai/skills/resolve?${query.toString()}`);
}
