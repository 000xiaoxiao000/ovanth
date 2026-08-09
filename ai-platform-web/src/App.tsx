import { useEffect, useMemo, useRef, useState } from 'react';
import {
  apiFetch,
  apiFetchBlob,
  BindingItem,
  ConfigResponse,
  FileItem,
  FileSkillImportItem,
  FileSkillPreviewItem,
  FileSkillPreviewResponse,
  ProviderItem,
  SkillItem,
  SkillResolveResponse,
  TaskDetail,
  TaskItem,
} from './api';

type TabKey = 'tasks' | 'skills' | 'providers' | 'session' | 'config' | 'files';
type ListTabKey = Exclude<TabKey, 'config'>;

type ListViewState = {
  search: string;
  page: number;
  pageSize: number;
};

const DEFAULT_LIST_VIEW: ListViewState = {
  search: '',
  page: 1,
  pageSize: 10,
};

function createListViewState(): Record<ListTabKey, ListViewState> {
  return {
    tasks: { ...DEFAULT_LIST_VIEW },
    skills: { ...DEFAULT_LIST_VIEW },
    files: { ...DEFAULT_LIST_VIEW },
    providers: { ...DEFAULT_LIST_VIEW },
    session: { ...DEFAULT_LIST_VIEW },
  };
}

const DEFAULT_API_BASE = import.meta.env.VITE_API_BASE_URL || '/api';
const STORAGE_KEY = {
  apiBase: 'ai-platform-api-base',
  token: 'ai-platform-console-token',
  tenantId: 'ai-platform-tenant-id',
};

const TENANT_OPTIONS = [
  { value: 'default', label: '默认空间' },
  { value: 'team-a', label: '团队空间' },
];

const APPLICATION_OPTIONS = [
  { value: 'default', label: '默认业务' },
  { value: 'customer-service', label: '客服业务' },
  { value: 'content', label: '内容业务' },
  { value: 'sales', label: '销售业务' },
];

const INTENT_OPTIONS = [
  { value: '', label: '自动选择场景' },
  { value: 'chat', label: '普通问答' },
  { value: 'model.generate', label: '生成内容' },
  { value: 'skill.run', label: '使用业务能力' },
  { value: 'tool.call', label: '读取外部系统' },
  { value: 'echo', label: '测试返回' },
];

const TASK_STATUS_OPTIONS = [
  { value: '', label: '全部状态' },
  { value: 'PENDING', label: '等待中' },
  { value: 'RUNNING', label: '处理中' },
  { value: 'DONE', label: '已完成' },
  { value: 'FAILED', label: '异常' },
  { value: 'CONFIRMED', label: '已通过' },
  { value: 'REJECTED', label: '已驳回' },
];

const SKILL_TYPE_OPTIONS = [
  { value: 'PROMPT', label: '文本处理' },
  { value: 'TOOL', label: '读取外部系统' },
  { value: 'FLOW', label: '组合处理' },
];

const SKILL_PRESETS = [
  {
    value: 'summary',
    label: '内容总结',
    name: '内容总结',
    description: '把长内容整理成简明摘要',
    instruction: '请把用户输入整理成简短、清晰的中文摘要，不要使用难懂术语。',
  },
  {
    value: 'writing',
    label: '文案改写',
    name: '文案改写',
    description: '把已有内容改得更清楚、更适合发布',
    instruction: '请保留原意，用更自然、易懂的中文改写。',
  },
  {
    value: 'customer_service',
    label: '客服回复',
    name: '客服回复',
    description: '根据客户问题生成礼貌、清楚的回复',
    instruction: '请用礼貌、简洁的语气回答客户问题，先解决问题，再给出下一步。',
  },
  {
    value: 'extract',
    label: '提取关键信息',
    name: '提取关键信息',
    description: '从内容中提取姓名、时间、金额、事项等信息',
    instruction: '请从用户输入中提取关键信息，输出清晰的条目。',
  },
  {
    value: 'classify',
    label: '内容分类',
    name: '内容分类',
    description: '把内容归到预设类别中',
    instruction: '请判断用户输入属于哪一类，并给出简短原因。',
  },
];

const MODEL_PRESETS = [
  {
    value: 'deepseek-chat',
    label: '深度求索通用对话',
    name: '深度求索',
    baseUrl: 'https://api.deepseek.com/v1',
    model: 'deepseek-chat',
  },
  {
    value: 'qwen-plus',
    label: '通义千问 通用对话',
    name: '通义千问',
    baseUrl: 'https://dashscope.aliyuncs.com/compatible-mode/v1',
    model: 'qwen-plus',
  },
  {
    value: 'gpt-4o-mini',
    label: '轻量通用对话',
    name: '通用模型',
    baseUrl: 'https://api.openai.com/v1',
    model: 'gpt-4o-mini',
  },
];

const MODEL_PROVIDER_OPTIONS = [
  { value: 'OPENAI_COMPATIBLE', label: '通用模型服务' },
];

const MAX_TOKENS_OPTIONS = [
  { value: 1024, label: '较短回复' },
  { value: 2048, label: '中等回复' },
  { value: 4096, label: '较长回复' },
  { value: 8192, label: '很长回复' },
];

const TEMPERATURE_OPTIONS = [
  { value: 0.1, label: '更稳定' },
  { value: 0.2, label: '稳定' },
  { value: 0.7, label: '更灵活' },
  { value: 1, label: '更有创意' },
];

const TIMEOUT_OPTIONS = [
  { value: 30, label: '等待 30 秒' },
  { value: 60, label: '等待 1 分钟' },
  { value: 120, label: '等待 2 分钟' },
  { value: 300, label: '等待 5 分钟' },
];

const TOOL_POLICY_OPTIONS = [
  { value: '', label: '不限制外部系统' },
  { value: '只允许查询资料，不允许修改业务数据', label: '只查询资料' },
  { value: '使用外部系统前需要人工确认', label: '使用前需要确认' },
  { value: '不允许使用外部系统', label: '不使用外部系统' },
];

const FIELD_LABELS: Record<string, string> = {
  text: '内容',
  input: '用户输入',
  user: '用户输入',
  system: '处理要求',
  skillKey: '能力',
  skillVersion: '版本',
  skillName: '能力名称',
  skillType: '能力用途',
  toolPolicy: '外部系统限制',
  bindConfig: '接入说明',
  applicationId: '业务',
  intent: '场景',
  status: '状态',
  error: '异常信息',
};

function loadStorage(key: string, fallback: string) {
  return localStorage.getItem(key) || fallback;
}

function saveStorage(key: string, value: string) {
  localStorage.setItem(key, value);
}

function formatTime(value?: string | null) {
  if (!value) return '-';
  return value.replace('T', ' ').slice(0, 19);
}

function formatBytes(value?: number | null) {
  if (value == null) return '-';
  if (value < 1024) return `${value} B`;
  const units = ['KB', 'MB', 'GB', 'TB'];
  let size = value / 1024;
  let unit = 0;
  while (size >= 1024 && unit < units.length - 1) {
    size /= 1024;
    unit += 1;
  }
  return `${size.toFixed(size >= 10 ? 0 : 1)} ${units[unit]}`;
}

function friendlyData(value: unknown): unknown {
  if (Array.isArray(value)) {
    return value.map(friendlyData);
  }
  if (value && typeof value === 'object') {
    return Object.fromEntries(Object.entries(value).map(([key, item]) => [
      FIELD_LABELS[key] || key,
      friendlyData(item),
    ]));
  }
  return value;
}

function pretty(value: unknown) {
  if (value == null || value === '') return '-';
  if (typeof value === 'string') {
    try {
      return JSON.stringify(friendlyData(JSON.parse(value)), null, 2);
    } catch {
      return value;
    }
  }
  return JSON.stringify(friendlyData(value), null, 2);
}

function optionLabel(options: Array<{ value: string; label: string }>, value?: string | null) {
  if (!value) return '默认';
  return options.find((item) => item.value === value)?.label || value;
}

function numberOptionLabel(options: Array<{ value: number; label: string }>, value?: number | null) {
  if (value == null) return '-';
  return options.find((item) => item.value === value)?.label || String(value);
}

function friendlyError(error: unknown) {
  const text = String(error).replace(/^Error:\s*/, '');
  if (text.includes('Failed to fetch')) return '连接不到平台服务，请确认服务已经启动';
  if (text.includes('HTTP 401') || text.includes('Unauthorized')) return '控制口令不正确';
  if (text.includes('HTTP 403') || text.includes('Forbidden')) return '控制口令不匹配';
  if (text.includes('HTTP 409')) return '控制口令已经存在';
  if (text.includes('HTTP 404') || text.includes('Not Found')) return '没有找到对应内容';
  if (text.includes('HTTP 500')) return '平台服务暂时异常，请稍后再试';
  return text || '操作失败';
}

function badge(status: string) {
  return <span className={`badge b-${status}`}>{optionLabel(TASK_STATUS_OPTIONS, status)}</span>;
}

function matchesSearch(values: Array<unknown>, search: string) {
  const query = search.trim().toLowerCase();
  if (!query) return true;
  return values.some((value) => String(value ?? '').toLowerCase().includes(query));
}

function pageSlice<T>(items: T[], page: number, pageSize: number) {
  const safePageSize = Math.max(pageSize, 1);
  const pageCount = Math.max(1, Math.ceil(items.length / safePageSize));
  const currentPage = Math.min(Math.max(page, 1), pageCount);
  const start = (currentPage - 1) * safePageSize;
  return {
    items: items.slice(start, start + safePageSize),
    pageCount,
    currentPage,
    start,
    end: Math.min(start + safePageSize, items.length),
  };
}

function App() {
  const [tab, setTab] = useState<TabKey>('tasks');
  const [apiBase, setApiBase] = useState(() => loadStorage(STORAGE_KEY.apiBase, DEFAULT_API_BASE));
  const [token, setToken] = useState(() => loadStorage(STORAGE_KEY.token, ''));
  const [tenantId, setTenantId] = useState(() => loadStorage(STORAGE_KEY.tenantId, 'default'));
  const [health, setHealth] = useState('unknown');
  const [message, setMessage] = useState('');
  const [messageKind, setMessageKind] = useState<'ok' | 'err' | ''>('');

  const [taskStatus, setTaskStatus] = useState('');
  const [tasks, setTasks] = useState<TaskItem[]>([]);
  const [taskDetail, setTaskDetail] = useState<TaskDetail | null>(null);
  const [sessionId, setSessionId] = useState('');
  const [sessionTasks, setSessionTasks] = useState<TaskItem[]>([]);

  const [skills, setSkills] = useState<SkillItem[]>([]);
  const [selectedSkillKey, setSelectedSkillKey] = useState('');
  const [skillVersions, setSkillVersions] = useState<SkillItem[]>([]);
  const [skillResolve, setSkillResolve] = useState<SkillResolveResponse | null>(null);
  const [skillResolveForm, setSkillResolveForm] = useState({
    applicationId: 'default',
    intent: '',
    skillKey: '',
    skillVersion: '',
  });
  const [skillForm, setSkillForm] = useState({
    skillKey: 'summary',
    skillName: '内容总结',
    skillType: 'PROMPT',
    version: 'v1',
    description: '把长内容整理成简明摘要',
    instruction: '请把用户输入整理成简短、清晰的中文摘要，不要使用难懂术语。',
    toolPolicy: '',
    enabled: true,
    defaultSkill: true,
  });
  const skillFormRef = useRef<HTMLDivElement | null>(null);
  const [editingSkillVersion, setEditingSkillVersion] = useState('');
  const [bindingForm, setBindingForm] = useState({
    applicationId: 'default',
    intent: '',
    skillKey: 'summary',
    bindConfig: '',
    enabled: true,
    defaultBinding: true,
  });
  const [bindings, setBindings] = useState<BindingItem[]>([]);

  const [providers, setProviders] = useState<ProviderItem[]>([]);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const [files, setFiles] = useState<FileItem[]>([]);
  const [selectedFileId, setSelectedFileId] = useState('');
  const [selectedFile, setSelectedFile] = useState<FileItem | null>(null);
  const [fileForm, setFileForm] = useState({
    displayName: '',
    description: '',
    tags: '',
    enabled: true,
  });
  const [dragActive, setDragActive] = useState(false);
  const [skillImportPreview, setSkillImportPreview] = useState<FileSkillPreviewItem[]>([]);
  const [skillImportSelection, setSkillImportSelection] = useState<Record<string, boolean>>({});
  const [skillImporting, setSkillImporting] = useState(false);
  const [providerForm, setProviderForm] = useState({
    name: 'default',
    providerType: 'OPENAI_COMPATIBLE',
    baseUrl: 'https://api.deepseek.com/v1',
    model: 'deepseek-chat',
    apiKey: '',
    maxTokens: 4096,
    temperature: 0.2,
    timeoutSeconds: 120,
    enabled: true,
    defaultProvider: true,
  });

  const [config, setConfig] = useState<ConfigResponse | null>(null);
  const [listView, setListView] = useState<Record<ListTabKey, ListViewState>>(() => createListViewState());

  const skillChoiceOptions = useMemo(() => {
    const known = new Set(SKILL_PRESETS.map((item) => item.value));
    return [
      ...SKILL_PRESETS,
      ...skills
        .filter((item) => !known.has(item.skillKey))
        .map((item) => ({ value: item.skillKey, label: item.skillName })),
    ];
  }, [skills]);

  const summary = useMemo(() => ({
    total: tasks.length,
    running: tasks.filter((t) => t.status === 'RUNNING').length,
    done: tasks.filter((t) => t.status === 'DONE' || t.status === 'CONFIRMED').length,
    failed: tasks.filter((t) => t.status === 'FAILED' || t.status === 'REJECTED').length,
  }), [tasks]);

  const taskView = useMemo(() => {
    const filtered = tasks.filter((item) => matchesSearch([
      item.taskId,
      item.applicationId,
      optionLabel(APPLICATION_OPTIONS, item.applicationId),
      item.intent,
      optionLabel(INTENT_OPTIONS, item.intent),
      item.skillKey,
      item.skillVersion,
      item.status,
      item.sessionId,
    ], listView.tasks.search));
    const page = pageSlice(filtered, listView.tasks.page, listView.tasks.pageSize);
    return { filtered, ...page };
  }, [tasks, listView.tasks]);

  const skillView = useMemo(() => {
    const filtered = skills.filter((item) => matchesSearch([
      item.skillKey,
      item.skillName,
      item.skillType,
      item.version,
      item.description,
      item.instruction,
      item.toolPolicy,
    ], listView.skills.search));
    const page = pageSlice(filtered, listView.skills.page, listView.skills.pageSize);
    return { filtered, ...page };
  }, [skills, listView.skills]);

  const fileView = useMemo(() => {
    const filtered = files.filter((item) => matchesSearch([
      item.fileId,
      item.displayName,
      item.originalName,
      item.contentType,
      item.description,
      item.tags,
    ], listView.files.search));
    const page = pageSlice(filtered, listView.files.page, listView.files.pageSize);
    return { filtered, ...page };
  }, [files, listView.files]);

  const providerView = useMemo(() => {
    const filtered = providers.filter((item) => matchesSearch([
      item.id,
      item.name,
      item.providerType,
      item.baseUrl,
      item.model,
      item.defaultProvider ? '当前' : '',
      item.enabled ? '启用' : '停用',
    ], listView.providers.search));
    const page = pageSlice(filtered, listView.providers.page, listView.providers.pageSize);
    return { filtered, ...page };
  }, [providers, listView.providers]);

  const skillImportSelectedCount = useMemo(() => {
    return skillImportPreview.filter((item) => skillImportSelection[String(item.index)] ?? (item.valid && item.suggestedSelected)).length;
  }, [skillImportPreview, skillImportSelection]);

  const sessionView = useMemo(() => {
    const filtered = sessionTasks.filter((item) => matchesSearch([
      item.taskId,
      item.intent,
      item.skillKey,
      item.skillVersion,
      item.status,
      item.createdAt,
      item.sessionId,
    ], listView.session.search));
    const page = pageSlice(filtered, listView.session.page, listView.session.pageSize);
    return { filtered, ...page };
  }, [sessionTasks, listView.session]);

  function updateListView(tabKey: ListTabKey, patch: Partial<ListViewState>) {
    setListView((prev) => ({
      ...prev,
      [tabKey]: {
        ...prev[tabKey],
        ...patch,
      },
    }));
  }

  useEffect(() => {
    saveStorage(STORAGE_KEY.apiBase, apiBase);
  }, [apiBase]);

  useEffect(() => {
    saveStorage(STORAGE_KEY.token, token);
  }, [token]);

  useEffect(() => {
    saveStorage(STORAGE_KEY.tenantId, tenantId);
  }, [tenantId]);

  useEffect(() => {
    refreshHealth();
    refreshConfig();
    refreshProviders();
    refreshSkills();
    refreshTasks();
  }, []);

  useEffect(() => {
    if (tab === 'tasks') refreshTasks();
    if (tab === 'skills') {
      refreshSkills();
      refreshBindings(bindingForm.applicationId);
      if (selectedSkillKey) refreshSkillVersions(selectedSkillKey);
    }
    if (tab === 'providers') refreshProviders();
    if (tab === 'session' && sessionId) refreshSessionTasks();
    if (tab === 'config') refreshConfig();
    if (tab === 'files') refreshFiles();
  }, [tab]);

  async function notify(text: string, kind: 'ok' | 'err' = 'ok') {
    setMessage(text);
    setMessageKind(kind);
    window.setTimeout(() => {
      setMessage('');
      setMessageKind('');
    }, 5000);
  }

  async function refreshHealth() {
    try {
      const rootBase = apiBase.replace(/\/api\/?$/, '');
      const res = await fetch(`${rootBase || ''}/actuator/health`);
      const data = await res.json();
      setHealth(data?.status === 'UP' ? '正常' : '异常');
    } catch {
      setHealth('异常');
    }
  }

  async function refreshTasks() {
    const query = new URLSearchParams();
    if (taskStatus) query.set('status', taskStatus);
    query.set('limit', '200');
    try {
      const data = await apiFetch<TaskItem[]>(apiBase, `/console/tasks?${query.toString()}`, {
        token,
        tenantId,
      });
      setTasks(data);
      if (data.length && !taskDetail) {
        await loadTask(data[0].taskId);
      }
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function loadTask(taskId: string) {
    try {
      const data = await apiFetch<TaskDetail>(apiBase, `/console/tasks/${taskId}`, {
        token,
        tenantId,
      });
      setTaskDetail(data);
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function confirmTask(taskId: string, confirmed: boolean) {
    try {
      await apiFetch(apiBase, `/console/tasks/${taskId}/confirm`, {
        method: 'POST',
        body: JSON.stringify({ confirmed }),
        token,
        tenantId,
      });
      await notify(confirmed ? '已通过' : '已驳回', 'ok');
      await refreshTasks();
      if (taskDetail?.taskId === taskId) {
        await loadTask(taskId);
      }
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function refreshSessionTasks() {
    if (!sessionId) return;
    try {
      const data = await apiFetch<TaskItem[]>(apiBase, `/console/sessions/${sessionId}/tasks?limit=50`, {
        token,
        tenantId,
      });
      setSessionTasks(data);
    } catch (err) {
      setSessionTasks([]);
      await notify(friendlyError(err), 'err');
    }
  }

  async function refreshSkills() {
    try {
      const data = await apiFetch<SkillItem[]>(apiBase, `/console/skills?tenantId=${encodeURIComponent(tenantId)}`, {
        token,
      });
      setSkills(data);
      if (data.length && !selectedSkillKey) {
        setSelectedSkillKey(data[0].skillKey);
        setSkillForm((prev) => ({ ...prev, skillKey: data[0].skillKey }));
        await refreshSkillVersions(data[0].skillKey);
        await refreshBindings(bindingForm.applicationId);
      }
      return data;
    } catch (err) {
      setSkills([]);
      await notify(friendlyError(err), 'err');
      return [];
    }
  }

  async function refreshSkillVersions(skillKey: string) {
    if (!skillKey) return;
    try {
      const data = await apiFetch<SkillItem[]>(apiBase, `/console/skills/${encodeURIComponent(skillKey)}/versions?tenantId=${encodeURIComponent(tenantId)}`, {
        token,
      });
      setSkillVersions(data);
      const current = data.find((item) => item.current) || data[0];
      if (current) {
        setSkillForm((prev) => ({
          ...prev,
          skillKey: current.skillKey,
          skillName: current.skillName,
          skillType: current.skillType,
          version: current.version,
          description: current.description || '',
          instruction: current.instruction || '',
          toolPolicy: current.toolPolicy || '',
          enabled: current.enabled,
          defaultSkill: !!current.current,
        }));
        setSelectedSkillKey(current.skillKey);
      } else {
        setSelectedSkillKey((currentKey) => currentKey === skillKey ? '' : currentKey);
        setEditingSkillVersion((currentEditing) => currentEditing.startsWith(`${skillKey}@`) ? '' : currentEditing);
      }
      return data;
    } catch (err) {
      setSkillVersions([]);
      await notify(friendlyError(err), 'err');
      return [];
    }
  }

  async function refreshBindings(applicationId = bindingForm.applicationId) {
    if (!applicationId) return;
    try {
      const data = await apiFetch<BindingItem[]>(
        apiBase,
        `/console/skill-bindings?tenantId=${encodeURIComponent(tenantId)}&applicationId=${encodeURIComponent(applicationId)}`,
        { token },
      );
      setBindings(data);
    } catch (err) {
      setBindings([]);
      await notify(friendlyError(err), 'err');
    }
  }

  async function refreshProviders() {
    try {
      const data = await apiFetch<ProviderItem[]>(apiBase, `/console/providers?tenantId=${encodeURIComponent(tenantId)}`, {
        token,
      });
      setProviders(data);
    } catch (err) {
      setProviders([]);
      await notify(friendlyError(err), 'err');
    }
  }

  async function refreshConfig() {
    try {
      const data = await apiFetch<ConfigResponse>(apiBase, '/console/config', { token, tenantId });
      setConfig(data);
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function refreshFiles() {
    try {
      const data = await apiFetch<FileItem[]>(apiBase, `/console/files?tenantId=${encodeURIComponent(tenantId)}`, {
        token,
      });
      setFiles(data);
      const current = data.find((item) => item.fileId === selectedFileId) || data[0] || null;
      setSelectedFile(current);
      setSelectedFileId(current?.fileId || '');
      setFileForm((prev) => current ? {
        displayName: current.displayName || '',
        description: current.description || '',
        tags: current.tags || '',
        enabled: current.enabled,
      } : prev);
    } catch (err) {
      setFiles([]);
      await notify(friendlyError(err), 'err');
    }
  }

  async function saveProvider() {
    try {
      await apiFetch(apiBase, `/console/providers?tenantId=${encodeURIComponent(tenantId)}`, {
        method: 'POST',
        token,
        body: JSON.stringify(providerForm),
        tenantId,
      });
      await notify('模型设置已保存', 'ok');
      await refreshProviders();
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function saveSkill() {
    try {
      await apiFetch(apiBase, `/console/skills?tenantId=${encodeURIComponent(tenantId)}`, {
        method: 'POST',
        token,
        tenantId,
        body: JSON.stringify({
          ...skillForm,
          publishedAt: null,
        }),
      });
      await notify('能力已保存', 'ok');
      await refreshSkills();
      await refreshSkillVersions(skillForm.skillKey);
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function publishSkill(skillKey: string, version: string) {
    try {
      await apiFetch(apiBase, `/console/skills/${encodeURIComponent(skillKey)}/publish?tenantId=${encodeURIComponent(tenantId)}`, {
        method: 'POST',
        token,
        tenantId,
        body: JSON.stringify({ version }),
      });
      await notify('版本已切换', 'ok');
      await refreshSkills();
      await refreshSkillVersions(skillKey);
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function setSkillEnabled(item: SkillItem, enabled: boolean) {
    try {
      await apiFetch(
        apiBase,
        `/console/skills/${encodeURIComponent(item.skillKey)}/versions/${encodeURIComponent(item.version)}/enabled?tenantId=${encodeURIComponent(tenantId)}`,
        {
          method: 'PUT',
          token,
          tenantId,
          body: JSON.stringify({ enabled }),
        },
      );
      await notify(enabled ? '能力已启用' : '能力已停用', 'ok');
      await refreshSkills();
      await refreshSkillVersions(item.skillKey);
      await refreshBindings(bindingForm.applicationId);
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function deleteSkillVersion(item: SkillItem) {
    if (!window.confirm(`确定删除 ${item.skillKey}@${item.version} 吗？删除最后一个版本会同时清理相关业务绑定。`)) {
      return;
    }
    try {
      await apiFetch(
        apiBase,
        `/console/skills/${encodeURIComponent(item.skillKey)}/versions/${encodeURIComponent(item.version)}?tenantId=${encodeURIComponent(tenantId)}`,
        {
          method: 'DELETE',
          token,
          tenantId,
        },
      );
      await notify('能力版本已删除', 'ok');
      setEditingSkillVersion((current) => current === `${item.skillKey}@${item.version}` ? '' : current);
      const updatedSkills = await refreshSkills();
      const skillStillExists = updatedSkills.some((skill) => skill.skillKey === item.skillKey);
      if (skillStillExists) {
        await refreshSkillVersions(item.skillKey);
      } else {
        const nextSkill = updatedSkills[0];
        if (nextSkill) {
          await refreshSkillVersions(nextSkill.skillKey);
        } else {
          setSkillVersions([]);
          applySkillPreset(SKILL_PRESETS[0].value);
          setSelectedSkillKey('');
        }
      }
      await refreshBindings(bindingForm.applicationId);
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function saveBinding() {
    try {
      await apiFetch(apiBase, `/console/skill-bindings?tenantId=${encodeURIComponent(tenantId)}`, {
        method: 'POST',
        token,
        tenantId,
        body: JSON.stringify(bindingForm),
      });
      await notify('绑定已保存', 'ok');
      await refreshBindings(bindingForm.applicationId);
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function uploadSelectedFiles(inputFiles: FileList | File[]) {
    const list = Array.from(inputFiles);
    if (!list.length) return;
    try {
      const formData = new FormData();
      list.forEach((file) => formData.append('files', file));
      formData.append('description', '');
      formData.append('tags', '');
      const data = await apiFetch<FileItem[]>(apiBase, `/console/files?tenantId=${encodeURIComponent(tenantId)}`, {
        method: 'POST',
        token,
        tenantId,
        body: formData,
      });
      await notify(`已上传 ${data.length} 个文件`, 'ok');
      await refreshFiles();
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function saveFile() {
    if (!selectedFile) return;
    try {
      await apiFetch(apiBase, `/console/files/${encodeURIComponent(selectedFile.fileId)}?tenantId=${encodeURIComponent(tenantId)}`, {
        method: 'PUT',
        token,
        tenantId,
        body: JSON.stringify(fileForm),
      });
      await notify('文件已更新', 'ok');
      await refreshFiles();
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function deleteFile(fileId: string) {
    try {
      await apiFetch(apiBase, `/console/files/${encodeURIComponent(fileId)}?tenantId=${encodeURIComponent(tenantId)}`, {
        method: 'DELETE',
        token,
        tenantId,
      });
      await notify('文件已删除', 'ok');
      await refreshFiles();
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function downloadFile(file: FileItem) {
    try {
      const blob = await apiFetchBlob(apiBase, `/console/files/${encodeURIComponent(file.fileId)}/download?tenantId=${encodeURIComponent(tenantId)}`, {
        token,
        tenantId,
      });
      const url = window.URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = file.displayName || file.originalName || 'file';
      document.body.appendChild(a);
      a.click();
      a.remove();
      window.URL.revokeObjectURL(url);
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function resolveSkill() {
    const query = new URLSearchParams({ applicationId: skillResolveForm.applicationId });
    if (skillResolveForm.intent) query.set('intent', skillResolveForm.intent);
    if (skillResolveForm.skillKey) query.set('skillKey', skillResolveForm.skillKey);
    if (skillResolveForm.skillVersion) query.set('skillVersion', skillResolveForm.skillVersion);
    query.set('tenantId', tenantId);
    try {
      const data = await apiFetch<SkillResolveResponse>(apiBase, `/ai/skills/resolve?${query.toString()}`);
      setSkillResolve(data);
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function loadSkillByKey(skillKey: string) {
    setSelectedSkillKey(skillKey);
    setSkillForm((prev) => ({ ...prev, skillKey }));
    setEditingSkillVersion('');
    await refreshSkillVersions(skillKey);
  }

  async function editSkillVersion(item: SkillItem) {
    setSkillForm((prev) => ({
      ...prev,
      skillKey: item.skillKey,
      version: item.version,
      skillName: item.skillName,
      skillType: item.skillType,
      description: item.description || '',
      instruction: item.instruction || '',
      toolPolicy: item.toolPolicy || '',
      enabled: item.enabled,
      defaultSkill: !!item.current,
    }));
    setSelectedSkillKey(item.skillKey);
    setEditingSkillVersion(`${item.skillKey}@${item.version}`);
    await notify(`正在编辑 ${item.skillKey}@${item.version}`, 'ok');
    requestAnimationFrame(() => {
      skillFormRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    });
  }

  async function loadFileById(fileId: string) {
    const current = files.find((item) => item.fileId === fileId) || null;
    setSelectedFileId(fileId);
    setSelectedFile(current);
    setSkillImportPreview([]);
    setSkillImportSelection({});
    if (current) {
      setFileForm({
        displayName: current.displayName || '',
        description: current.description || '',
        tags: current.tags || '',
        enabled: current.enabled,
      });
    }
  }

  async function previewSkillImport(file: FileItem) {
    try {
      setSkillImporting(true);
      setSelectedFileId(file.fileId);
      setSelectedFile(file);
      const data = await apiFetch<FileSkillPreviewResponse>(
        apiBase,
        `/console/files/${encodeURIComponent(file.fileId)}/skill-preview?tenantId=${encodeURIComponent(tenantId)}`,
        { token, tenantId },
      );
      setSkillImportPreview(data.items || []);
      setSkillImportSelection(Object.fromEntries((data.items || []).map((item) => [
        String(item.index),
        item.valid && item.suggestedSelected,
      ])));
      await notify(`已解析 ${data.items?.length || 0} 个能力候选`, 'ok');
    } catch (err) {
      setSkillImportPreview([]);
      setSkillImportSelection({});
      await notify(friendlyError(err), 'err');
    } finally {
      setSkillImporting(false);
    }
  }

  async function importSelectedSkills() {
    if (!selectedFile) return;
    const items: FileSkillImportItem[] = skillImportPreview
      .filter((item) => skillImportSelection[String(item.index)] ?? (item.valid && item.suggestedSelected))
      .map((item) => ({
        selected: true,
        skillKey: item.skillKey,
        skillName: item.skillName,
        skillType: item.skillType,
        description: item.description || null,
        instruction: item.instruction || null,
        toolPolicy: item.toolPolicy || null,
        version: item.version,
        enabled: item.enabled,
        defaultSkill: item.defaultSkill,
      }));
    if (!items.length) {
      await notify('请选择至少一个能力候选', 'err');
      return;
    }
    try {
      setSkillImporting(true);
      const data = await apiFetch<{ imported: number }>(
        apiBase,
        `/console/files/${encodeURIComponent(selectedFile.fileId)}/skill-import?tenantId=${encodeURIComponent(tenantId)}`,
        {
          method: 'POST',
          token,
          tenantId,
          body: JSON.stringify({ items }),
        },
      );
      await notify(`已导入 ${data.imported} 个能力`, 'ok');
      await refreshSkills();
      await refreshSkillVersions(skillForm.skillKey);
    } catch (err) {
      await notify(friendlyError(err), 'err');
    } finally {
      setSkillImporting(false);
    }
  }

  async function reloadCurrentTab() {
    if (tab === 'tasks') return refreshTasks();
    if (tab === 'skills') {
      await refreshSkills();
      await refreshBindings(bindingForm.applicationId);
    }
    if (tab === 'providers') return refreshProviders();
    if (tab === 'config') return refreshConfig();
    if (tab === 'session') return refreshSessionTasks();
    if (tab === 'files') return refreshFiles();
  }

  function applySkillPreset(skillKey: string) {
    const preset = SKILL_PRESETS.find((item) => item.value === skillKey);
    setSkillForm((prev) => ({
      ...prev,
      skillKey,
      skillName: preset?.name || prev.skillName,
      skillType: 'PROMPT',
      description: preset?.description || prev.description,
      instruction: preset?.instruction || prev.instruction,
    }));
  }

  function applyModelPreset(model: string) {
    const preset = MODEL_PRESETS.find((item) => item.model === model);
    if (!preset) return;
    setProviderForm((prev) => ({
      ...prev,
      name: preset.name,
      providerType: 'OPENAI_COMPATIBLE',
      baseUrl: preset.baseUrl,
      model: preset.model,
    }));
  }

  function renderListControls(
    tabKey: ListTabKey,
    total: number,
    pageCount: number,
    currentPage: number,
    start: number,
    end: number,
    placeholder: string,
  ) {
    const state = listView[tabKey];
    return (
      <div className="list-controls">
        <input
          className="list-search"
          value={state.search}
          onChange={(e) => updateListView(tabKey, { search: e.target.value, page: 1 })}
          placeholder={placeholder}
        />
        <select
          value={state.pageSize}
          onChange={(e) => updateListView(tabKey, { pageSize: Number(e.target.value), page: 1 })}
        >
          <option value={10}>每页 10 条</option>
          <option value={20}>每页 20 条</option>
          <option value={50}>每页 50 条</option>
          <option value={100}>每页 100 条</option>
        </select>
        <div className="pager">
          <span className="pager-info">
            {total ? `${start + 1}-${end} / ${total}` : '0 / 0'}
          </span>
          <button
            className="ghost"
            disabled={currentPage <= 1}
            onClick={() => updateListView(tabKey, { page: currentPage - 1 })}
          >
            上一页
          </button>
          <span className="pager-info">{currentPage} / {pageCount}</span>
          <button
            className="ghost"
            disabled={currentPage >= pageCount}
            onClick={() => updateListView(tabKey, { page: currentPage + 1 })}
          >
            下一页
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="shell">
      <section className="hero">
        <div className="hero-top">
          <div>
            <h1>AI 平台控制台</h1>
            <p>任务记录、会话历史、模型设置、业务能力、版本发布与接入</p>
          </div>
          <div className="health">平台状态: {health}</div>
        </div>
        <div className="cards">
          <div className="card"><span>任务总数</span><strong>{summary.total}</strong><small>当前列表中的记录</small></div>
          <div className="card"><span>处理中</span><strong>{summary.running}</strong><small>正在执行的记录</small></div>
          <div className="card"><span>已完成</span><strong>{summary.done}</strong><small>已经结束的记录</small></div>
          <div className="card"><span>异常</span><strong>{summary.failed}</strong><small>需要关注的记录</small></div>
        </div>
      </section>

      <section className="toolbar">
        <input value={apiBase} onChange={(e) => setApiBase(e.target.value)} placeholder="接口地址" />
        <input value={token} onChange={(e) => setToken(e.target.value)} placeholder="控制口令（可选）" type="password" />
        <select value={tenantId} onChange={(e) => setTenantId(e.target.value)}>
          {TENANT_OPTIONS.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
        </select>
        <button className="primary" onClick={() => { saveStorage(STORAGE_KEY.apiBase, apiBase); saveStorage(STORAGE_KEY.token, token); saveStorage(STORAGE_KEY.tenantId, tenantId); reloadCurrentTab(); }}>保存设置</button>
        <button onClick={reloadCurrentTab}>刷新当前页</button>
      </section>

      <nav className="tabs">
        {(['tasks', 'skills', 'files', 'providers', 'session', 'config'] as TabKey[]).map((item) => (
          <button key={item} className={item === tab ? 'tab active' : 'tab'} onClick={() => setTab(item)}>
            {item === 'tasks' && '任务记录'}
            {item === 'skills' && '能力中心'}
            {item === 'files' && '文件中心'}
            {item === 'providers' && '模型设置'}
            {item === 'session' && '会话历史'}
            {item === 'config' && '平台信息'}
          </button>
        ))}
      </nav>

      {tab === 'tasks' && (
        <section className="split">
          <div className="panel">
            <h3>任务列表</h3>
            {renderListControls('tasks', taskView.filtered.length, taskView.pageCount, taskView.currentPage, taskView.start, taskView.end, '搜索记录编号、业务、场景、能力')}
            <div className="bar" style={{ marginTop: 10 }}>
              <select value={taskStatus} onChange={(e) => setTaskStatus(e.target.value)}>
                {TASK_STATUS_OPTIONS.map((item) => <option key={item.value || 'all'} value={item.value}>{item.label}</option>)}
              </select>
              <button className="primary" onClick={refreshTasks}>刷新列表</button>
            </div>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>记录编号</th><th>业务</th><th>场景</th><th>能力</th><th>版本</th><th>状态</th><th>操作</th>
                  </tr>
                </thead>
                <tbody>
                  {taskView.items.map((task) => (
                    <tr key={task.taskId}>
                      <td><code>{task.taskId}</code></td>
                      <td>{optionLabel(APPLICATION_OPTIONS, task.applicationId)}</td>
                      <td>{optionLabel(INTENT_OPTIONS, task.intent)}</td>
                      <td>{task.skillKey || '-'}</td>
                      <td>{task.skillVersion || '-'}</td>
                      <td>{badge(task.status)}</td>
                      <td className="row-actions">
                        <button className="ghost" onClick={() => loadTask(task.taskId)}>查看</button>
                        {task.status === 'DONE' && (
                          <>
                            <button className="ok" onClick={() => confirmTask(task.taskId, true)}>通过</button>
                            <button className="danger" onClick={() => confirmTask(task.taskId, false)}>驳回</button>
                          </>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
              {!taskView.filtered.length && <div className="empty">暂无记录</div>}
            </div>
          </div>

          <div className="panel">
            <h3>记录详情</h3>
            {taskDetail ? (
              <>
                <div className="kv">
                  <span className="k">记录编号</span><span><code>{taskDetail.taskId}</code></span>
                  <span className="k">状态</span><span>{badge(taskDetail.status)}</span>
                  <span className="k">业务</span><span>{optionLabel(APPLICATION_OPTIONS, taskDetail.applicationId)}</span>
                  <span className="k">场景</span><span>{optionLabel(INTENT_OPTIONS, taskDetail.intent)}</span>
                  <span className="k">能力</span><span>{taskDetail.skillKey || '-'}</span>
                  <span className="k">版本</span><span>{taskDetail.skillVersion || '-'}</span>
                  <span className="k">会话编号</span><span>{taskDetail.sessionId || '-'}</span>
                  <span className="k">异常信息</span><span>{taskDetail.error || '-'}</span>
                </div>
                <h3 style={{ marginTop: 14 }}>输入内容</h3>
                <pre>{pretty(taskDetail.payload)}</pre>
                <h3>补充信息</h3>
                <pre>{pretty(taskDetail.context)}</pre>
              </>
            ) : (
              <div className="empty">选择一条记录查看</div>
            )}
          </div>
        </section>
      )}

      {tab === 'skills' && (
        <section className="split">
          <div className="panel">
            <h3>能力列表</h3>
            {renderListControls('skills', skillView.filtered.length, skillView.pageCount, skillView.currentPage, skillView.start, skillView.end, '搜索编号、名称、用途、版本')}
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>编号</th><th>名称</th><th>用途</th><th>版本</th><th>状态</th><th>操作</th>
                  </tr>
                </thead>
                <tbody>
                  {skillView.items.map((item) => (
                    <tr key={`${item.skillKey}-${item.version}`}>
                      <td><code>{item.skillKey}</code>{item.current ? <span className="chip">当前</span> : null}</td>
                      <td>{item.skillName}</td>
                      <td>{optionLabel(SKILL_TYPE_OPTIONS, item.skillType)}</td>
                      <td>{item.version}</td>
                      <td>{item.enabled ? '启用' : '停用'}</td>
                      <td className="row-actions">
                        <button className="ghost" onClick={() => loadSkillByKey(item.skillKey)}>版本</button>
                        <button className="ghost" onClick={() => setSkillEnabled(item, !item.enabled)}>{item.enabled ? '停用' : '启用'}</button>
                        <button className="ok" onClick={() => publishSkill(item.skillKey, item.version)}>设为当前</button>
                        <button className="danger" onClick={() => deleteSkillVersion(item)}>删除</button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
              {!skillView.filtered.length && <div className="empty">当前空间还没有能力</div>}
            </div>

            <h3 style={{ marginTop: 16 }}>版本历史</h3>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>版本</th><th>状态</th><th>发布时间</th><th>说明</th><th>操作</th>
                  </tr>
                </thead>
                <tbody>
                  {skillVersions.map((item) => (
                    <tr
                      key={`${item.skillKey}-${item.version}`}
                      className={editingSkillVersion === `${item.skillKey}@${item.version}` ? 'selected-row' : ''}
                    >
                      <td><code>{item.version}</code>{item.current ? <span className="chip">当前</span> : null}</td>
                      <td>{item.enabled ? '启用' : '停用'}</td>
                      <td>{formatTime(item.publishedAt)}</td>
                      <td>{item.description || '-'}</td>
                      <td className="row-actions">
                        <button className="ghost" onClick={() => editSkillVersion(item)}>编辑</button>
                        <button className="ghost" onClick={() => setSkillEnabled(item, !item.enabled)}>{item.enabled ? '停用' : '启用'}</button>
                        <button className="ok" onClick={() => publishSkill(item.skillKey, item.version)}>设为当前</button>
                        <button className="danger" onClick={() => deleteSkillVersion(item)}>删除</button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
              {!skillVersions.length && <div className="empty">点击一个能力查看版本</div>}
            </div>

            <h3 style={{ marginTop: 16 }}>能力匹配</h3>
            <div className="bar">
              <select value={skillResolveForm.applicationId} onChange={(e) => setSkillResolveForm((prev) => ({ ...prev, applicationId: e.target.value }))}>
                {APPLICATION_OPTIONS.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
              </select>
              <select value={skillResolveForm.intent} onChange={(e) => setSkillResolveForm((prev) => ({ ...prev, intent: e.target.value }))}>
                {INTENT_OPTIONS.map((item) => <option key={item.value || 'auto'} value={item.value}>{item.label}</option>)}
              </select>
              <select value={skillResolveForm.skillKey} onChange={(e) => setSkillResolveForm((prev) => ({ ...prev, skillKey: e.target.value }))}>
                <option value="">自动选择能力</option>
                {skillChoiceOptions.map((item) => (
                  <option key={item.value} value={item.value}>{item.label}</option>
                ))}
              </select>
              <select value={skillResolveForm.skillVersion} onChange={(e) => setSkillResolveForm((prev) => ({ ...prev, skillVersion: e.target.value }))}>
                <option value="">使用当前版本</option>
                <option value="v1">版本 1</option>
                <option value="v2">版本 2</option>
                <option value="v3">版本 3</option>
              </select>
              <button className="primary" onClick={resolveSkill}>匹配</button>
            </div>
            {skillResolve && (
              <pre>{pretty(skillResolve)}</pre>
            )}
          </div>

          <div className="stack">
            <div className="panel" ref={skillFormRef}>
              <h3>{editingSkillVersion ? `编辑能力 ${editingSkillVersion}` : '新增或更新能力'}</h3>
              <div className="bar">
                <select value={skillForm.skillKey} onChange={(e) => applySkillPreset(e.target.value)}>
                  {skillChoiceOptions.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
                </select>
                <input value={skillForm.skillName} onChange={(e) => setSkillForm((prev) => ({ ...prev, skillName: e.target.value }))} placeholder="能力名称" />
              </div>
              <div className="bar">
                <select value={skillForm.skillType} onChange={(e) => setSkillForm((prev) => ({ ...prev, skillType: e.target.value }))}>
                  {SKILL_TYPE_OPTIONS.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
                </select>
                <select value={skillForm.version} onChange={(e) => setSkillForm((prev) => ({ ...prev, version: e.target.value }))}>
                  <option value="v1">版本 1</option>
                  <option value="v2">版本 2</option>
                  <option value="v3">版本 3</option>
                </select>
              </div>
              <input value={skillForm.description} onChange={(e) => setSkillForm((prev) => ({ ...prev, description: e.target.value }))} placeholder="能力说明" />
              <div style={{ marginTop: 10 }}><textarea value={skillForm.instruction} onChange={(e) => setSkillForm((prev) => ({ ...prev, instruction: e.target.value }))} placeholder="处理要求" /></div>
              <div style={{ marginTop: 10 }}>
                <select value={skillForm.toolPolicy} onChange={(e) => setSkillForm((prev) => ({ ...prev, toolPolicy: e.target.value }))}>
                  {TOOL_POLICY_OPTIONS.map((item) => <option key={item.value || 'none'} value={item.value}>{item.label}</option>)}
                </select>
              </div>
              <div className="bar">
                <label><input type="checkbox" checked={skillForm.enabled} onChange={(e) => setSkillForm((prev) => ({ ...prev, enabled: e.target.checked }))} /> 启用</label>
                <label><input type="checkbox" checked={skillForm.defaultSkill} onChange={(e) => setSkillForm((prev) => ({ ...prev, defaultSkill: e.target.checked }))} /> 当前版本</label>
                <button className="primary" onClick={saveSkill}>保存能力</button>
              </div>
            </div>

            <div className="panel">
              <h3>接入业务</h3>
              <div className="bar">
                <select value={bindingForm.applicationId} onChange={(e) => setBindingForm((prev) => ({ ...prev, applicationId: e.target.value }))}>
                  {APPLICATION_OPTIONS.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
                </select>
                <select value={bindingForm.intent} onChange={(e) => setBindingForm((prev) => ({ ...prev, intent: e.target.value }))}>
                  {INTENT_OPTIONS.map((item) => <option key={item.value || 'auto'} value={item.value}>{item.label}</option>)}
                </select>
                <select value={bindingForm.skillKey} onChange={(e) => setBindingForm((prev) => ({ ...prev, skillKey: e.target.value }))}>
                  {skillChoiceOptions.map((item) => (
                    <option key={item.value} value={item.value}>{item.label}</option>
                  ))}
                </select>
              </div>
              <textarea value={bindingForm.bindConfig} onChange={(e) => setBindingForm((prev) => ({ ...prev, bindConfig: e.target.value }))} placeholder="绑定说明（可选）" />
              <div className="bar">
                <label><input type="checkbox" checked={bindingForm.enabled} onChange={(e) => setBindingForm((prev) => ({ ...prev, enabled: e.target.checked }))} /> 启用</label>
                <label><input type="checkbox" checked={bindingForm.defaultBinding} onChange={(e) => setBindingForm((prev) => ({ ...prev, defaultBinding: e.target.checked }))} /> 默认绑定</label>
                <button className="primary" onClick={saveBinding}>保存绑定</button>
              </div>
            </div>

            <div className="panel">
              <h3>当前接入</h3>
              <div className="table-wrap">
                <table>
                  <thead><tr><th>业务</th><th>场景</th><th>能力</th><th>状态</th><th>说明</th></tr></thead>
                  <tbody>
                    {bindings.map((item) => (
                      <tr key={`${item.applicationId}-${item.intent || 'default'}-${item.skillKey}`}>
                        <td>{optionLabel(APPLICATION_OPTIONS, item.applicationId)}</td>
                        <td>{optionLabel(INTENT_OPTIONS, item.intent)}</td>
                        <td><code>{item.skillKey}</code>{item.defaultBinding ? <span className="chip">默认</span> : null}</td>
                        <td>{item.enabled ? '启用' : '停用'}</td>
                        <td>{item.bindConfig || '-'}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              {!bindings.length && <div className="empty">当前业务还没有接入能力</div>}
            </div>
          </div>
        </section>
      )}

      {tab === 'files' && (
        <section className="split">
          <div className="panel">
            <h3>上传文件</h3>
            <div
              className={dragActive ? 'dropzone active' : 'dropzone'}
              onDragOver={(e) => { e.preventDefault(); setDragActive(true); }}
              onDragLeave={() => setDragActive(false)}
              onDrop={(e) => {
                e.preventDefault();
                setDragActive(false);
                void uploadSelectedFiles(e.dataTransfer.files);
              }}
            >
              <strong>拖动文件到这里</strong>
              <span>支持多文件上传</span>
              <div className="row-actions" style={{ marginTop: 12 }}>
                <button className="primary" onClick={() => fileInputRef.current?.click()}>选择文件</button>
                <button onClick={refreshFiles}>刷新列表</button>
              </div>
              <input
                ref={fileInputRef}
                type="file"
                multiple
                hidden
                onChange={(e) => {
                  if (e.target.files) void uploadSelectedFiles(e.target.files);
                  e.currentTarget.value = '';
                }}
              />
            </div>

            <h3 style={{ marginTop: 16 }}>文件列表</h3>
            {renderListControls('files', fileView.filtered.length, fileView.pageCount, fileView.currentPage, fileView.start, fileView.end, '搜索文件名、标签、说明')}
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>名称</th><th>大小</th><th>状态</th><th>更新时间</th><th>操作</th>
                  </tr>
                </thead>
                <tbody>
                  {fileView.items.map((item) => (
                    <tr key={item.fileId} className={item.fileId === selectedFileId ? 'selected-row' : ''}>
                      <td>
                        <div><code>{item.displayName}</code></div>
                        <div className="subtle">{item.originalName}</div>
                      </td>
                      <td>{formatBytes(item.sizeBytes)}</td>
                      <td>{item.enabled ? '启用' : '停用'}</td>
                      <td>{formatTime(item.updatedAt || item.uploadedAt)}</td>
                      <td className="row-actions">
                        <button className="ghost" onClick={() => loadFileById(item.fileId)}>编辑</button>
                        <button className="ghost" onClick={() => previewSkillImport(item)}>{skillImporting ? '解析中' : '导入能力'}</button>
                        <button className="ok" onClick={() => downloadFile(item)}>下载</button>
                        <button className="danger" onClick={() => deleteFile(item.fileId)}>删除</button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
              {!fileView.filtered.length && <div className="empty">当前空间还没有文件</div>}
            </div>
          </div>

          <div className="panel">
            <h3>文件详情</h3>
            {selectedFile ? (
              <>
                <div className="kv">
                  <span className="k">文件编号</span><span><code>{selectedFile.fileId}</code></span>
                  <span className="k">原始名称</span><span>{selectedFile.originalName}</span>
                  <span className="k">显示名称</span><span>{selectedFile.displayName}</span>
                  <span className="k">类型</span><span>{selectedFile.contentType || '-'}</span>
                  <span className="k">大小</span><span>{formatBytes(selectedFile.sizeBytes)}</span>
                  <span className="k">更新时间</span><span>{formatTime(selectedFile.updatedAt || selectedFile.uploadedAt)}</span>
                </div>
                <div style={{ marginTop: 14 }} className="stacked-form">
                  <input
                    value={fileForm.displayName}
                    onChange={(e) => setFileForm((prev) => ({ ...prev, displayName: e.target.value }))}
                    placeholder="显示名称"
                  />
                  <input
                    value={fileForm.tags}
                    onChange={(e) => setFileForm((prev) => ({ ...prev, tags: e.target.value }))}
                    placeholder="标签"
                  />
                  <textarea
                    value={fileForm.description}
                    onChange={(e) => setFileForm((prev) => ({ ...prev, description: e.target.value }))}
                    placeholder="文件说明"
                  />
                  <div className="bar">
                    <label><input type="checkbox" checked={fileForm.enabled} onChange={(e) => setFileForm((prev) => ({ ...prev, enabled: e.target.checked }))} /> 启用</label>
                    <button className="primary" onClick={saveFile}>保存修改</button>
                  </div>
                </div>
                <h3 style={{ marginTop: 16 }}>导入到能力中心</h3>
                <div className="bar">
                  <button className="primary" onClick={() => previewSkillImport(selectedFile)} disabled={skillImporting}>
                    {skillImporting ? '解析中' : '预览导入'}
                  </button>
                  <button onClick={() => { setSkillImportPreview([]); setSkillImportSelection({}); }}>清空预览</button>
                  <button className="ok" onClick={importSelectedSkills} disabled={!skillImportPreview.length || skillImporting}>
                    导入选中项
                  </button>
                  <span className="subtle">已选 {skillImportSelectedCount} 项</span>
                </div>
                {skillImportPreview.length ? (
                  <div className="table-wrap" style={{ marginTop: 10 }}>
                    <table>
                      <thead>
                        <tr>
                          <th>选中</th><th>编号</th><th>名称</th><th>用途</th><th>版本</th><th>状态</th><th>说明</th>
                        </tr>
                      </thead>
                      <tbody>
                        {skillImportPreview.map((item) => {
                          const checked = skillImportSelection[String(item.index)] ?? (item.valid && item.suggestedSelected);
                          return (
                            <tr key={`${item.index}-${item.skillKey}`}>
                              <td>
                                <input
                                  type="checkbox"
                                  checked={checked}
                                  disabled={!item.valid}
                                  onChange={(e) => setSkillImportSelection((prev) => ({ ...prev, [String(item.index)]: e.target.checked }))}
                                />
                              </td>
                              <td><code>{item.skillKey}</code></td>
                              <td>{item.skillName}</td>
                              <td>{optionLabel(SKILL_TYPE_OPTIONS, item.skillType)}</td>
                              <td>{item.version}</td>
                              <td>{item.valid ? '可导入' : '需要修正'}</td>
                              <td>{item.reason || item.description || '-'}</td>
                            </tr>
                          );
                        })}
                      </tbody>
                    </table>
                  </div>
                ) : (
                  <div className="empty" style={{ paddingTop: 8 }}>先点击“预览导入”解析文件内容</div>
                )}
              </>
            ) : (
              <div className="empty">选择一个文件查看和编辑</div>
            )}
          </div>
        </section>
      )}

      {tab === 'providers' && (
        <section className="split">
          <div className="panel">
            <h3>模型列表</h3>
            {renderListControls('providers', providerView.filtered.length, providerView.pageCount, providerView.currentPage, providerView.start, providerView.end, '搜索名称、模型、地址、类型')}
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>名称</th><th>类型</th><th>模型</th><th>地址</th><th>状态</th>
                  </tr>
                </thead>
                <tbody>
                  {providerView.items.map((item) => (
                    <tr key={`${item.id}`}>
                      <td>{item.name}{item.defaultProvider ? <span className="chip">当前</span> : null}</td>
                      <td>{optionLabel(MODEL_PROVIDER_OPTIONS, item.providerType)}</td>
                      <td>{optionLabel(MODEL_PRESETS, item.model)}</td>
                      <td>{item.baseUrl}</td>
                      <td>{item.enabled ? '启用' : '停用'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {!providerView.filtered.length && <div className="empty">当前空间尚未设置模型</div>}
          </div>

          <div className="panel">
            <h3>新增或更新模型</h3>
            <div className="bar">
              <select value={providerForm.model} onChange={(e) => applyModelPreset(e.target.value)}>
                {MODEL_PRESETS.map((item) => <option key={item.value} value={item.model}>{item.label}</option>)}
              </select>
              <select value={providerForm.providerType} onChange={(e) => setProviderForm((prev) => ({ ...prev, providerType: e.target.value }))}>
                {MODEL_PROVIDER_OPTIONS.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
              </select>
              <input value={providerForm.baseUrl} onChange={(e) => setProviderForm((prev) => ({ ...prev, baseUrl: e.target.value }))} placeholder="服务地址" />
            </div>
            <div className="bar">
              <input value={providerForm.apiKey} onChange={(e) => setProviderForm((prev) => ({ ...prev, apiKey: e.target.value }))} type="password" placeholder="访问密钥（留空保持原值）" />
            </div>
            <div className="bar">
              <select value={providerForm.maxTokens} onChange={(e) => setProviderForm((prev) => ({ ...prev, maxTokens: Number(e.target.value) }))}>
                {MAX_TOKENS_OPTIONS.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
              </select>
              <select value={providerForm.temperature} onChange={(e) => setProviderForm((prev) => ({ ...prev, temperature: Number(e.target.value) }))}>
                {TEMPERATURE_OPTIONS.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
              </select>
              <select value={providerForm.timeoutSeconds} onChange={(e) => setProviderForm((prev) => ({ ...prev, timeoutSeconds: Number(e.target.value) }))}>
                {TIMEOUT_OPTIONS.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
              </select>
            </div>
            <div className="bar">
              <label><input type="checkbox" checked={providerForm.enabled} onChange={(e) => setProviderForm((prev) => ({ ...prev, enabled: e.target.checked }))} /> 启用</label>
              <label><input type="checkbox" checked={providerForm.defaultProvider} onChange={(e) => setProviderForm((prev) => ({ ...prev, defaultProvider: e.target.checked }))} /> 当前模型</label>
              <button className="primary" onClick={saveProvider}>保存设置</button>
            </div>
          </div>
        </section>
      )}

      {tab === 'session' && (
        <section className="panel">
          <h3>按会话查看</h3>
          <div className="bar">
            <input value={sessionId} onChange={(e) => setSessionId(e.target.value)} placeholder="会话编号" />
            <button className="primary" onClick={refreshSessionTasks}>查询历史</button>
          </div>
          {renderListControls('session', sessionView.filtered.length, sessionView.pageCount, sessionView.currentPage, sessionView.start, sessionView.end, '搜索记录编号、场景、能力')}
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>记录编号</th><th>场景</th><th>能力</th><th>状态</th><th>创建时间</th><th>操作</th>
                </tr>
              </thead>
              <tbody>
                {sessionView.items.map((item) => (
                  <tr key={item.taskId}>
                    <td><code>{item.taskId}</code></td>
                    <td>{optionLabel(INTENT_OPTIONS, item.intent)}</td>
                    <td>{item.skillKey || '-'}</td>
                    <td>{badge(item.status)}</td>
                    <td>{formatTime(item.createdAt)}</td>
                    <td><button className="ghost" onClick={() => loadTask(item.taskId)}>查看</button></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {!sessionView.filtered.length && <div className="empty">该会话暂无记录</div>}
        </section>
      )}

      {tab === 'config' && (
        <section className="split">
          <div className="panel">
            <h3>平台信息</h3>
            {config ? (
              <div className="kv">
                <span className="k">默认模型</span><span>{optionLabel(MODEL_PRESETS, config.model.model)}</span>
                <span className="k">模型地址</span><span>{config.model.baseUrl}</span>
                <span className="k">回复长度</span><span>{numberOptionLabel(MAX_TOKENS_OPTIONS, config.model.maxTokens)}</span>
                <span className="k">回答风格</span><span>{numberOptionLabel(TEMPERATURE_OPTIONS, config.model.temperature)}</span>
                <span className="k">等待时间</span><span>{numberOptionLabel(TIMEOUT_OPTIONS, config.model.timeoutSeconds)}</span>
                <span className="k">访问密钥</span><span>{config.model.apiKeyConfigured ? '已配置' : '未配置'}</span>
                <span className="k">外部系统地址</span><span>{config.toolGateway.baseUrl}</span>
                <span className="k">自动读取外部系统</span><span>{config.toolGateway.discoverable ? '已开启' : '未开启'}</span>
              </div>
            ) : (
              <div className="empty">暂无配置</div>
            )}
          </div>
          <div className="panel">
            <h3>外部系统</h3>
            <div className="empty">
              {config?.toolGateway.discoverable ? '平台会自动读取可用的外部系统。' : '暂未开启自动读取外部系统。'}
            </div>
          </div>
        </section>
      )}

      {message && <div className={`toast ${messageKind}`}>{message}</div>}
    </div>
  );
}

export default App;
