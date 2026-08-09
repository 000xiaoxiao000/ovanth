import { useEffect, useMemo, useState } from 'react';
import {
  apiFetch,
  BindingItem,
  BootstrapTokenResponse,
  ConfigResponse,
  ProviderItem,
  SkillItem,
  SkillResolveResponse,
  TaskDetail,
  TaskItem,
} from './api';

type TabKey = 'tasks' | 'skills' | 'providers' | 'session' | 'config';

const DEFAULT_API_BASE = import.meta.env.VITE_API_BASE_URL || '/api';
const STORAGE_KEY = {
  apiBase: 'ai-platform-api-base',
  token: 'ai-platform-admin-token',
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
  if (text.includes('HTTP 401') || text.includes('Unauthorized')) return '管理口令不正确';
  if (text.includes('HTTP 403') || text.includes('Forbidden')) return '当前账号没有操作权限';
  if (text.includes('HTTP 409')) return '管理口令已经存在';
  if (text.includes('HTTP 404') || text.includes('Not Found')) return '没有找到对应内容';
  if (text.includes('HTTP 500')) return '平台服务暂时异常，请稍后再试';
  return text || '操作失败';
}

function badge(status: string) {
  return <span className={`badge b-${status}`}>{optionLabel(TASK_STATUS_OPTIONS, status)}</span>;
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
  const [taskLimit, setTaskLimit] = useState(50);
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
    if (!token) return;
    const query = new URLSearchParams();
    if (taskStatus) query.set('status', taskStatus);
    query.set('limit', String(taskLimit));
    try {
      const data = await apiFetch<TaskItem[]>(apiBase, `/admin/tasks?${query.toString()}`, {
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

  async function generateAdminToken() {
    try {
      const data = await apiFetch<BootstrapTokenResponse>(apiBase, '/admin/bootstrap-token', {
        method: 'POST',
      });
      setToken(data.adminToken);
      saveStorage(STORAGE_KEY.token, data.adminToken);
      await notify('管理口令已生成', 'ok');
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function loadTask(taskId: string) {
    try {
      const data = await apiFetch<TaskDetail>(apiBase, `/admin/tasks/${taskId}`, {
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
      await apiFetch(apiBase, `/admin/tasks/${taskId}/confirm`, {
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
    if (!token || !sessionId) return;
    try {
      const data = await apiFetch<TaskItem[]>(apiBase, `/admin/sessions/${sessionId}/tasks?limit=50`, {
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
    if (!token) return;
    try {
      const data = await apiFetch<SkillItem[]>(apiBase, `/admin/skills?tenantId=${encodeURIComponent(tenantId)}`, {
        token,
      });
      setSkills(data);
      if (data.length && !selectedSkillKey) {
        setSelectedSkillKey(data[0].skillKey);
        setSkillForm((prev) => ({ ...prev, skillKey: data[0].skillKey }));
        await refreshSkillVersions(data[0].skillKey);
        await refreshBindings(bindingForm.applicationId);
      }
    } catch (err) {
      setSkills([]);
      await notify(friendlyError(err), 'err');
    }
  }

  async function refreshSkillVersions(skillKey: string) {
    if (!token || !skillKey) return;
    try {
      const data = await apiFetch<SkillItem[]>(apiBase, `/admin/skills/${encodeURIComponent(skillKey)}/versions?tenantId=${encodeURIComponent(tenantId)}`, {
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
      }
    } catch (err) {
      setSkillVersions([]);
      await notify(friendlyError(err), 'err');
    }
  }

  async function refreshBindings(applicationId = bindingForm.applicationId) {
    if (!token || !applicationId) return;
    try {
      const data = await apiFetch<BindingItem[]>(
        apiBase,
        `/admin/skill-bindings?tenantId=${encodeURIComponent(tenantId)}&applicationId=${encodeURIComponent(applicationId)}`,
        { token },
      );
      setBindings(data);
    } catch (err) {
      setBindings([]);
      await notify(friendlyError(err), 'err');
    }
  }

  async function refreshProviders() {
    if (!token) return;
    try {
      const data = await apiFetch<ProviderItem[]>(apiBase, `/admin/providers?tenantId=${encodeURIComponent(tenantId)}`, {
        token,
      });
      setProviders(data);
    } catch (err) {
      setProviders([]);
      await notify(friendlyError(err), 'err');
    }
  }

  async function refreshConfig() {
    if (!token) return;
    try {
      const data = await apiFetch<ConfigResponse>(apiBase, '/admin/config', { token, tenantId });
      setConfig(data);
    } catch (err) {
      await notify(friendlyError(err), 'err');
    }
  }

  async function saveProvider() {
    if (!token) {
      await notify('请输入管理口令', 'err');
      return;
    }
    try {
      await apiFetch(apiBase, `/admin/providers?tenantId=${encodeURIComponent(tenantId)}`, {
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
      await apiFetch(apiBase, `/admin/skills?tenantId=${encodeURIComponent(tenantId)}`, {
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
      await apiFetch(apiBase, `/admin/skills/${encodeURIComponent(skillKey)}/publish?tenantId=${encodeURIComponent(tenantId)}`, {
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

  async function saveBinding() {
    try {
      await apiFetch(apiBase, `/admin/skill-bindings?tenantId=${encodeURIComponent(tenantId)}`, {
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
    await refreshSkillVersions(skillKey);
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
        <input value={token} onChange={(e) => setToken(e.target.value)} placeholder="管理口令" type="password" />
        <button onClick={generateAdminToken}>生成口令</button>
        <select value={tenantId} onChange={(e) => setTenantId(e.target.value)}>
          {TENANT_OPTIONS.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
        </select>
        <button className="primary" onClick={() => { saveStorage(STORAGE_KEY.apiBase, apiBase); saveStorage(STORAGE_KEY.token, token); saveStorage(STORAGE_KEY.tenantId, tenantId); reloadCurrentTab(); }}>保存设置</button>
        <button onClick={reloadCurrentTab}>刷新当前页</button>
      </section>

      <nav className="tabs">
        {(['tasks', 'skills', 'providers', 'session', 'config'] as TabKey[]).map((item) => (
          <button key={item} className={item === tab ? 'tab active' : 'tab'} onClick={() => setTab(item)}>
            {item === 'tasks' && '任务记录'}
            {item === 'skills' && '能力中心'}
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
            <div className="bar">
              <select value={taskStatus} onChange={(e) => setTaskStatus(e.target.value)}>
                {TASK_STATUS_OPTIONS.map((item) => <option key={item.value || 'all'} value={item.value}>{item.label}</option>)}
              </select>
              <select value={taskLimit} onChange={(e) => setTaskLimit(Number(e.target.value))}>
                <option value={20}>显示 20 条</option>
                <option value={50}>显示 50 条</option>
                <option value={100}>显示 100 条</option>
                <option value={200}>显示 200 条</option>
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
                  {tasks.map((task) => (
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
              {!tasks.length && <div className="empty">暂无记录</div>}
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
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>编号</th><th>名称</th><th>用途</th><th>版本</th><th>状态</th><th>操作</th>
                  </tr>
                </thead>
                <tbody>
                  {skills.map((item) => (
                    <tr key={`${item.skillKey}-${item.version}`}>
                      <td><code>{item.skillKey}</code>{item.current ? <span className="chip">当前</span> : null}</td>
                      <td>{item.skillName}</td>
                      <td>{optionLabel(SKILL_TYPE_OPTIONS, item.skillType)}</td>
                      <td>{item.version}</td>
                      <td>{item.enabled ? '启用' : '停用'}</td>
                      <td className="row-actions">
                        <button className="ghost" onClick={() => loadSkillByKey(item.skillKey)}>版本</button>
                        <button className="ok" onClick={() => publishSkill(item.skillKey, item.version)}>设为当前</button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
              {!skills.length && <div className="empty">当前空间还没有能力</div>}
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
                    <tr key={`${item.skillKey}-${item.version}`}>
                      <td><code>{item.version}</code>{item.current ? <span className="chip">当前</span> : null}</td>
                      <td>{item.enabled ? '启用' : '停用'}</td>
                      <td>{formatTime(item.publishedAt)}</td>
                      <td>{item.description || '-'}</td>
                      <td className="row-actions">
                        <button className="ghost" onClick={() => setSkillForm((prev) => ({ ...prev, skillKey: item.skillKey, version: item.version, skillName: item.skillName, skillType: item.skillType, description: item.description || '', instruction: item.instruction || '', toolPolicy: item.toolPolicy || '', enabled: item.enabled, defaultSkill: !!item.current }))}>编辑</button>
                        <button className="ok" onClick={() => publishSkill(item.skillKey, item.version)}>设为当前</button>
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
            <div className="panel">
              <h3>新增或更新能力</h3>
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

      {tab === 'providers' && (
        <section className="split">
          <div className="panel">
            <h3>模型列表</h3>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>名称</th><th>类型</th><th>模型</th><th>地址</th><th>状态</th>
                  </tr>
                </thead>
                <tbody>
                  {providers.map((item) => (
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
            {!providers.length && <div className="empty">当前空间尚未设置模型</div>}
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
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>记录编号</th><th>场景</th><th>能力</th><th>状态</th><th>创建时间</th><th>操作</th>
                </tr>
              </thead>
              <tbody>
                {sessionTasks.map((item) => (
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
          {!sessionTasks.length && <div className="empty">该会话暂无记录</div>}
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
