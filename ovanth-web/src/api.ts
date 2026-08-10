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
  enabled: boolean;
  defaultSkill?: boolean;
  current?: boolean;
  version: string;
  publishedAt?: string;
};

export type BindingItem = {
  applicationId: string;
  intent?: string | null;
  skillKey: string;
  enabled: boolean;
  defaultBinding?: boolean;
  bindConfig?: string | null;
  createdAt?: string;
};

export type ProviderItem = {
  id: number;
  tenantId: string;
  name: string;
  providerType: string;
  baseUrl: string;
  model: string;
  apiKeyConfigured: boolean;
  enabled: boolean;
  defaultProvider: boolean;
  maxTokens: number;
  temperature: number;
  timeoutSeconds: number;
};

export type FileItem = {
  fileId: string;
  originalName: string;
  displayName: string;
  contentType?: string | null;
  sizeBytes: number;
  description?: string | null;
  tags?: string | null;
  enabled: boolean;
  createdAt?: string;
  updatedAt?: string;
  uploadedAt?: string;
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
  version: string;
  enabled: boolean;
  defaultSkill: boolean;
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
  version: string;
  enabled: boolean;
  defaultSkill: boolean;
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
};

export type SkillResolveResponse = {
  resolved: boolean;
  tenantId?: string;
  skillKey?: string;
  skillVersion?: string;
  skillName?: string;
  skillType?: string;
  description?: string;
  toolPolicy?: string;
  applicationId?: string;
  intent?: string;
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
