import { apiFetch, type ConfigResponse, type ProviderItem } from '@/api';
import type { RequestCtx } from '@/services/types';

export type ProviderFormValue = {
  name: string;
  providerType: string;
  baseUrl: string;
  model: string;
  apiKey: string;
  maxTokens: number;
  temperature: number;
  timeoutSeconds: number;
  enabled: boolean;
  defaultProvider: boolean;
};

/**
 * 模型列表。
 * ⚠️ 原实现只传 token（**不带 X-Tenant-Id 头**）。
 */
export async function listProviders(ctx: RequestCtx): Promise<ProviderItem[]> {
  return apiFetch<ProviderItem[]>(
    ctx.apiBase,
    `/console/providers?tenantId=${encodeURIComponent(ctx.tenantId)}`,
    { token: ctx.token },
  );
}

/** 保存模型设置。带 token + tenantId 头。 */
export async function saveProvider(ctx: RequestCtx, form: ProviderFormValue): Promise<void> {
  await apiFetch<void>(
    ctx.apiBase,
    `/console/providers?tenantId=${encodeURIComponent(ctx.tenantId)}`,
    {
      method: 'POST',
      token: ctx.token,
      body: JSON.stringify(form),
      tenantId: ctx.tenantId,
    },
  );
}

/** 平台信息。带 token + tenantId 头。 */
export async function getConfig(ctx: RequestCtx): Promise<ConfigResponse> {
  return apiFetch<ConfigResponse>(ctx.apiBase, '/console/config', {
    token: ctx.token,
    tenantId: ctx.tenantId,
  });
}

/**
 * 健康检查。
 * ⚠️ 保留原 root 推导：apiBase.replace(/\/api\/?$/, '') + '/actuator/health'，
 * 且使用原生 fetch（不走 apiFetch，无 token/tenant 头）。
 */
export async function getHealth(apiBase: string): Promise<string> {
  try {
    const rootBase = apiBase.replace(/\/api\/?$/, '');
    const res = await fetch(`${rootBase || ''}/actuator/health`);
    const data = await res.json();
    return data?.status === 'UP' ? '正常' : '异常';
  } catch {
    return '异常';
  }
}
