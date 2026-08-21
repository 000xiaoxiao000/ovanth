export type TaskItem = {
  taskId: string;
  applicationId: string;
  intent: string;
  sessionId?: string | null;
  skillKey?: string | null;
  skillVersion?: string | null;
  status: string;
  aiGenerated?: boolean;
  createdAt?: string;
  confirmedAt?: string;
};

export type TaskDetail = TaskItem & {
  context?: unknown;
  payload?: unknown;
  error?: string | null;
  updatedAt?: string;
};

export type SkillItem = {
  skillKey: string;
  skillName: string;
  skillType: string;
  description?: string | null;
  instruction?: string | null;
  toolPolicy?: string | null;
  flowConfig?: string | null;
  enabled: boolean;
  defaultSkill?: boolean;
  current?: boolean;
  version: string;
  publishedAt?: string | null;
  createdAt?: string | null;
  status?: string;
};

/** 能力主档列表项（重构后 /api/console/capabilities） */
export type CapabilitySummary = {
  skillKey: string;
  skillName: string;
  skillType: string;
  description?: string | null;
  enabled: boolean;
  currentVersion?: string | null;
  publishedAt?: string | null;
  versionCount: number;
};

/** 能力版本项（重构后 /api/console/capabilities/{skillKey}/versions） */
export type CapabilityVersionSummary = {
  version: string;
  status: string;
  current: boolean;
  instruction?: string | null;
  toolPolicy?: string | null;
  flowConfig?: string | null;
  sourceType?: string;
  sourceFileId?: string | null;
  sourceFileMissing?: boolean;
  createdAt?: string | null;
  publishedAt?: string | null;
};

export type CapabilityDetail = {
  summary: CapabilitySummary;
  currentVersion?: CapabilityVersionSummary | null;
  versions: CapabilityVersionSummary[];
};

export type BindingItem = {
  id?: number;
  applicationId: string;
  intent?: string | null;
  skillKey: string;
  enabled: boolean;
  priority?: number;
  defaultBinding?: boolean;
  bindConfig?: string | null;
  createdAt?: string | null;
};

export type ProviderItem = {
  id: number;
  tenantId: string;
  name: string;
  providerType: string;
  baseUrl: string;
  model: string;
  /** 仅在保存成功后由后端回显明文，列表接口不返回该字段。 */
  apiKey?: string;
  apiKeyConfigured: boolean;
  enabled: boolean;
  defaultProvider: boolean;
  maxTokens: number;
  temperature: number;
  timeoutSeconds: number;
  /** 最后更新时间，ISO-8601 字符串；列表接口返回，保存接口不返回。 */
  updatedAt?: string;
};

export type FileItem = {
  fileId: string;
  originalName: string;
  displayName: string;
  contentType?: string | null;
  sizeBytes: number;
  checksumSha256?: string | null;
  description?: string | null;
  tags?: string | null;
  enabled: boolean;
  createdAt?: string | null;
  updatedAt?: string | null;
  uploadedAt?: string | null;
  tenantId?: string;
  storagePath?: string;
};

export type FileSkillPreviewItem = {
  index: number;
  skillKey: string;
  skillName: string;
  skillType: string;
  description?: string | null;
  instruction?: string | null;
  toolPolicy?: string | null;
  flowConfig?: string | null;
  version: string;
  enabled: boolean;
  defaultSkill?: boolean;
  valid: boolean;
  reason?: string | null;
  suggestedSelected: boolean;
};

export type FileSkillPreviewResponse = {
  fileId: string;
  fileName: string;
  items: FileSkillPreviewItem[];
};

export type FileSkillImportItem = {
  selected: boolean;
  skillKey: string;
  skillName: string;
  skillType: string;
  description?: string | null;
  instruction?: string | null;
  toolPolicy?: string | null;
  flowConfig?: string | null;
  version: string;
  enabled: boolean;
  defaultSkill?: boolean;
};

export type ConfigResponse = {
  model: {
    baseUrl: string;
    model: string;
    maxTokens: number;
    temperature: number;
    timeoutSeconds: number;
    apiKeyConfigured: boolean;
  };
  toolGateway: {
    baseUrl: string;
    discoverable: boolean;
    tools: unknown;
  };
  connectors: Array<{
    connectorId: string;
    type: string;
    displayName: string;
    enabled: boolean;
    updatedAt: string;
  }>;
};

export type SkillResolveResponse = {
  resolved: boolean;
  tenantId?: string;
  skillKey?: string | null;
  skillVersion?: string | null;
  skillName?: string | null;
  skillType?: string | null;
  description?: string | null;
  toolPolicy?: string | null;
  applicationId?: string | null;
  intent?: string | null;
};

type FetchOptions = RequestInit & { token?: string; tenantId?: string };

export async function apiFetch<T>(baseUrl: string, path: string, options: FetchOptions = {}): Promise<T> {
  const url = `${baseUrl}${path}`;
  const headers = new Headers(options.headers);
  if (options.token) {
    headers.set('X-Console-Token', options.token);
  }
  if (!(options.body instanceof FormData)) {
    headers.set('Content-Type', headers.get('Content-Type') || 'application/json');
  } else {
    headers.delete('Content-Type');
  }
  if (options.tenantId) {
    headers.set('X-Tenant-Id', options.tenantId);
  }
  const res = await fetch(url, {
    ...options,
    headers,
  });
  if (!res.ok) {
    const body = await res.text().catch(() => '');
    throw new Error(body || `HTTP ${res.status}`);
  }
  if (res.status === 204) {
    return undefined as T;
  }
  return (await res.json()) as T;
}

export async function apiFetchBlob(baseUrl: string, path: string, options: FetchOptions = {}) {
  const url = `${baseUrl}${path}`;
  const headers = new Headers(options.headers);
  if (options.token) {
    headers.set('X-Console-Token', options.token);
  }
  if (options.tenantId) {
    headers.set('X-Tenant-Id', options.tenantId);
  }
  const res = await fetch(url, {
    ...options,
    headers,
  });
  if (!res.ok) {
    const body = await res.text().catch(() => '');
    throw new Error(body || `HTTP ${res.status}`);
  }
  return await res.blob();
}

export async function apiFetchText(baseUrl: string, path: string, options: FetchOptions = {}) {
  const url = `${baseUrl}${path}`;
  const headers = new Headers(options.headers);
  if (options.token) {
    headers.set('X-Console-Token', options.token);
  }
  if (options.tenantId) {
    headers.set('X-Tenant-Id', options.tenantId);
  }
  const res = await fetch(url, {
    ...options,
    headers,
  });
  if (!res.ok) {
    const body = await res.text().catch(() => '');
    throw new Error(body || `HTTP ${res.status}`);
  }
  return await res.text();
}
