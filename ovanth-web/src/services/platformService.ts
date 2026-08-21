import { apiFetch, type ConfigResponse, type ProviderItem } from '@/api';
import type { RequestCtx } from '@/services/types';

export type ProviderFormValue = {
  /** 模型名称，同时作为后端唯一键 name（upsert）。 */
  name: string;
  /** 提供商预设 key：openai / deepseek / qwen / custom，用于驱动接口地址回填。 */
  providerKey?: string;
  providerType: string;
  baseUrl: string;
  model: string;
  apiKey: string;
  maxTokens: number;
  temperature: number;
  timeoutSeconds: number;
  enabled: boolean;
  defaultProvider: boolean;
  /**
   * 前端标记：该模型在后端是否已保存过访问密钥。
   * 编辑已有模型且 apiKey 为空时，用来提示“已设置，留空保持原值”。
   */
  apiKeyConfigured?: boolean;
};

/**
 * 模型列表。租户统一走 X-Tenant-Id 头（P8）。
 */
export async function listProviders(ctx: RequestCtx): Promise<ProviderItem[]> {
  return apiFetch<ProviderItem[]>(ctx.apiBase, '/console/providers', {
    token: ctx.token,
    tenantId: ctx.tenantId,
  });
}

/**
 * 查看已保存模型的访问密钥明文。
 * 列表接口出于安全不返回明文，仅在用户主动点击眼睛图标时调用。
 */
export async function getProviderSecret(ctx: RequestCtx, name: string): Promise<string | null> {
  const secret = await apiFetch<string | null>(
    ctx.apiBase,
    `/console/providers/${encodeURIComponent(name)}/secret`,
    {
      token: ctx.token,
      tenantId: ctx.tenantId,
    },
  );
  return secret ?? null;
}

/**
 * 保存模型设置。带 token + tenantId 头。
 * 返回保存后的模型设定（含后端回显的明文 apiKey），供保存成功后立即回填表单。
 */
export async function saveProvider(ctx: RequestCtx, form: ProviderFormValue): Promise<ProviderItem> {
  return apiFetch<ProviderItem>(ctx.apiBase, '/console/providers', {
    method: 'POST',
    token: ctx.token,
    body: JSON.stringify(form),
    tenantId: ctx.tenantId,
  });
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

// ── Connectors ──────────────────────────────────────────────────────────────

export type ConnectorType = 'JIRA' | 'ZENTAO' | 'TAPD' | 'GIT' | 'COVERAGE';

export type ConnectorFieldDef = {
  key: string;
  label: string;
  placeholder?: string;
  /** 表单字段含义说明（卡片/输入框下方 hint）。 */
  hint?: string;
  secret?: boolean;
  required?: boolean;
  /** true 表示折叠到"高级设置"里，默认 false（必填或常用字段展示在外）。 */
  advanced?: boolean;
  /** 仅当 Git 切换为"用户名+密码"模式时展示（token 模式下隐藏）。 */
  basicOnly?: boolean;
  /** 当 kind === 'select' 时表示下拉选项。 */
  kind?: 'text' | 'password' | 'select';
  options?: { value: string; label: string }[];
};

export type ConnectorTypeSchema = {
  value: ConnectorType;
  label: string;
  /** 卡片副标题（一句话讲清这个连接器能做什么）。 */
  description: string;
  /** 用于卡片左侧的 lucide 风格图标名（来自 components/ui/icons.tsx）。 */
  iconName: 'FolderIcon' | 'CheckCircleIcon' | 'LayoutGridIcon' | 'CpuIcon' | 'ActivityIcon';
  /** 非敏感配置字段（对应 ovanth adapter 读取的 configJson keys） */
  config: ConnectorFieldDef[];
  /** 敏感凭证字段（对应 ovanth adapter 读取的 secretJson keys） */
  secret: ConnectorFieldDef[];
};

/**
 * 各连接器类型在前端表单里需要的字段，key 必须与 ovanth 各 adapter 实际读取的
 * cfgNode / secretNode 字段名一一对应，否则同步时 adapter 报 configInvalid。
 */
export const CONNECTOR_SCHEMAS: ConnectorTypeSchema[] = [
  {
    value: 'JIRA',
    label: 'JIRA',
    iconName: 'CheckCircleIcon',
    description: '同步 Atlassian JIRA 上的需求与缺陷到 ovanth 知识库',
    config: [
      { key: 'baseUrl', label: '站点地址', placeholder: 'https://xxx.atlassian.net', required: true, hint: '团队 JIRA Cloud 的根域名' },
      { key: 'projectKey', label: '项目 Key', placeholder: '如 WEB3', required: true, hint: 'JIRA 项目设置页可见，如 WEB3 / PROJ' },
    ],
    secret: [
      { key: 'email', label: '账号邮箱', placeholder: 'bot@xxx.com', required: true },
      { key: 'apiToken', label: 'API Token', secret: true, required: true, hint: '在 id.atlassian.com → API tokens 生成' },
    ],
  },
  {
    value: 'ZENTAO',
    label: '禅道',
    iconName: 'FolderIcon',
    description: '同步禅道项目管理系统的需求/任务/用例',
    config: [
      { key: 'baseUrl', label: '禅道地址', placeholder: 'https://zentao.xxx.com', required: true, hint: '禅道站点的根域名' },
      { key: 'productId', label: '产品 ID', placeholder: '留空使用第一个产品', advanced: true, hint: '多产品时指定，禅道后台 → 产品设置可查' },
    ],
    secret: [
      { key: 'username', label: '账号', required: true },
      { key: 'password', label: '密码', secret: true, required: true },
    ],
  },
  {
    value: 'TAPD',
    label: 'TAPD',
    iconName: 'LayoutGridIcon',
    description: '同步腾讯 TAPD 项目的需求/缺陷/用例',
    config: [
      { key: 'baseUrl', label: 'API 地址', placeholder: 'https://api.tapd.cn', advanced: true, hint: '默认 https://api.tapd.cn，企业版需替换' },
      { key: 'workspaceId', label: 'Workspace ID', placeholder: '数字 ID', required: true, hint: 'TAPD 项目设置 → 工作区 ID' },
    ],
    secret: [
      { key: 'apiUser', label: 'API 用户', required: true, hint: 'TAPD 用户中心的账号名，非邮箱' },
      { key: 'apiPassword', label: 'API 密码', secret: true, required: true, hint: '在 TAPD 个人设置 → API Token 生成' },
    ],
  },
  {
    value: 'GIT',
    label: 'Git 仓库',
    iconName: 'CpuIcon',
    description: '拉取 Git 仓库源码/目录结构供 AI 分析',
    config: [
      {
        key: 'provider',
        label: '托管平台',
        kind: 'select',
        required: true,
        options: [
          { value: 'GITHUB', label: 'GitHub' },
          { value: 'GITLAB', label: 'GitLab' },
        ],
      },
      { key: 'apiBase', label: 'API 地址', placeholder: '默认走 public', advanced: true, hint: '自建 GitLab/GHE 才需要，例如 https://gitlab.xxx.com/api/v4' },
      { key: 'repoUrl', label: '仓库', placeholder: 'owner/repo', required: true, hint: '仓库短名，如 anthropics/claude-code' },
      // 注：defaultBranch 已删除。adapter 默认 main，业务线同步时按需传 range.branch 覆盖。
    ],
    secret: [
      { key: 'token', label: '访问令牌', secret: true, required: true, hint: 'GitHub PAT 或 GitLab token，scope: repo' },
      { key: 'username', label: '用户名', required: true, basicOnly: true, hint: 'GitLab 账号（邮箱或用户名）' },
      { key: 'password', label: '密码', secret: true, required: true, basicOnly: true, hint: 'GitLab 密码；若站点已禁用密码登录，请改用访问令牌' },
    ],
  },
  {
    value: 'COVERAGE',
    label: '测试覆盖率',
    iconName: 'ActivityIcon',
    description: '接入测试覆盖率报告（Jacoco/Cobertura 等）',
    config: [
      { key: 'reportPath', label: '报告路径', placeholder: '如 coverage/index.html', required: true, hint: '相对构建产物根目录或绝对路径' },
    ],
    secret: [],
  },
];

export type ConnectorFormValue = {
  connectorId: string;
  type: ConnectorType;
  displayName: string;
  enabled: boolean;
  description: string;
  config: Record<string, string>;
  secret: Record<string, string>;
};

/** 生成一个本地短随机串，避免瞬间点击冲突。 */
function rand(len: string): string {
  return Math.random().toString(36).slice(2, 8);
}

/** 默认 connectorId：<type小写>-<4位日期>-<4位随机>，例如 jira-0820-a3f1。 */
export function defaultConnectorId(type: ConnectorType): string {
  const d = new Date();
  const day = `${d.getMonth() + 1}`.padStart(2, '0') + `${d.getDate()}`.padStart(2, '0');
  return `${type.toLowerCase()}-${day}-${rand('x').slice(0, 4)}`;
}

/** 默认显示名：JIRA 主线。 */
export function defaultDisplayName(type: ConnectorType, label: string): string {
  return `${label} 主线`;
}

/** 新建/更新连接器（upsert 语义）。tenant 由 ctx 自动注入 X-Tenant-Id，无需 body 传。 */
export async function upsertConnector(
  ctx: RequestCtx,
  body: {
    connectorId: string;
    type: string;
    displayName: string;
    config: Record<string, unknown>;
    secret: Record<string, unknown>;
    enabled: boolean;
    description?: string;
  },
): Promise<void> {
  await apiFetch<void>(ctx.apiBase, '/console/connectors', {
    method: 'POST',
    token: ctx.token,
    tenantId: ctx.tenantId,
    body: JSON.stringify(body),
  });
}
