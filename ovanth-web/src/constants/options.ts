export type Option = { value: string; label: string };
export type NumberOption = { value: number; label: string };

export type SkillPreset = {
  value: string;
  label: string;
  name: string;
  description: string;
  instruction: string;
};

export type ModelPreset = {
  value: string;
  label: string;
  name: string;
  baseUrl: string;
  model: string;
};

export const DEFAULT_API_BASE: string = import.meta.env.VITE_API_BASE_URL || '/api';

export const STORAGE_KEY = {
  apiBase: 'ovanth-api-base',
  token: 'ovanth-console-token',
  tenantId: 'ovanth-tenant-id',
};

export const TENANT_OPTIONS: Option[] = [
  { value: 'default', label: '默认空间' },
  { value: 'team-a', label: '团队空间' },
];

export const APPLICATION_OPTIONS: Option[] = [
  { value: 'default', label: '默认业务' },
  { value: 'customer-service', label: '客服业务' },
  { value: 'content', label: '内容业务' },
  { value: 'sales', label: '销售业务' },
];

export const INTENT_OPTIONS: Option[] = [
  { value: '', label: '自动选择场景' },
  { value: 'chat', label: '普通问答' },
  { value: 'model.generate', label: '生成内容' },
  { value: 'skill.run', label: '使用业务能力' },
  { value: 'tool.call', label: '读取外部系统' },
  { value: 'echo', label: '测试返回' },
];

/**
 * 任务状态选项：与 ovanth 后端 AiDraftStatus 真实枚举对齐
 * （PENDING / RUNNING / DONE / FAILED / CONFIRMED / REJECTED）。
 * 历史曾误改为 PROCESSING，ovanth 真实值是 RUNNING，已修正。
 */
export const TASK_STATUS_OPTIONS: Option[] = [
  { value: '', label: '全部状态' },
  { value: 'PENDING', label: '等待中' },
  { value: 'RUNNING', label: '执行中' },
  { value: 'DONE', label: '已完成' },
  { value: 'FAILED', label: '已失败' },
  { value: 'CONFIRMED', label: '已通过' },
  { value: 'REJECTED', label: '已驳回' },
];

export const SKILL_TYPE_OPTIONS: Option[] = [
  { value: 'PROMPT', label: '文本处理' },
  { value: 'TOOL', label: '读取外部系统' },
  { value: 'FLOW', label: '组合处理' },
];

export const SKILL_PRESETS: SkillPreset[] = [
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

export const MODEL_PRESETS: ModelPreset[] = [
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

/**
 * 模型提供商预设（仅支持 OpenAI 兼容协议 API）。
 * 选择预设会自动回填接口地址；选「自定义」则不预设地址，由用户手填。
 * 后端按 name（=模型名称）做唯一键 upsert，providerType 仅用于展示归类。
 */
export type ProviderPreset = {
  key: string;
  label: string;
  baseUrl: string;
};

export const PROVIDER_PRESETS: ProviderPreset[] = [
  { key: 'deepseek', label: 'DeepSeek', baseUrl: 'https://api.deepseek.com/v1' },
  { key: 'openai', label: 'OpenAI', baseUrl: 'https://api.openai.com/v1' },
  { key: 'qwen', label: '通义千问', baseUrl: 'https://dashscope.aliyuncs.com/compatible-mode/v1' },
  { key: 'custom', label: '自定义', baseUrl: '' },
];

/** providerType 存储值：兼容协议 / 自定义。 */
export const PROVIDER_TYPE = {
  COMPATIBLE: 'OPENAI_COMPATIBLE',
  CUSTOM: 'CUSTOM',
} as const;

/** providerType -> 中文标签 */
export const PROVIDER_TYPE_LABELS: Record<string, string> = {
  OPENAI_COMPATIBLE: 'OpenAI 兼容',
  CUSTOM: '自定义',
};

/** 根据接口地址推断提供商的 preset key；匹配不到返回 'custom'。 */
export function providerKeyByBaseUrl(baseUrl?: string): string {
  if (!baseUrl) return 'custom';
  const hit = PROVIDER_PRESETS.find(
    (p) => p.key !== 'custom' && p.baseUrl && baseUrl.startsWith(p.baseUrl),
  );
  return hit ? hit.key : 'custom';
}

export const MAX_TOKENS_OPTIONS: NumberOption[] = [
  { value: 1024, label: '较短回复' },
  { value: 2048, label: '中等回复' },
  { value: 4096, label: '较长回复' },
  { value: 8192, label: '很长回复' },
];

export const TEMPERATURE_OPTIONS: NumberOption[] = [
  { value: 0.1, label: '更稳定' },
  { value: 0.2, label: '稳定' },
  { value: 0.7, label: '更灵活' },
  { value: 1, label: '更有创意' },
];

export const TIMEOUT_OPTIONS: NumberOption[] = [
  { value: 30, label: '等待 30 秒' },
  { value: 60, label: '等待 1 分钟' },
  { value: 120, label: '等待 2 分钟' },
  { value: 300, label: '等待 5 分钟' },
];

export const TOOL_POLICY_OPTIONS: Option[] = [
  { value: '', label: '不限制外部系统' },
  { value: '只允许查询资料，不允许修改业务数据', label: '只查询资料' },
  { value: '使用外部系统前需要人工确认', label: '使用前需要确认' },
  { value: '不允许使用外部系统', label: '不使用外部系统' },
];

export const FIELD_LABELS: Record<string, string> = {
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

/**
 * 默认版本下拉（兜底）。当 skillVersions 还没回来时给个 v1/v2/v3，
 * 实际使用处（SkillForm）应基于已有版本 + 当前表单 value 计算最终 options。
 */
export const SKILL_VERSION_OPTIONS: Option[] = [
  { value: 'v1', label: '版本 1' },
  { value: 'v2', label: '版本 2' },
  { value: 'v3', label: '版本 3' },
];

/** 能力匹配用的版本下拉（首项为「使用当前版本」） */
export const SKILL_RESOLVE_VERSION_OPTIONS: Option[] = [
  { value: '', label: '使用当前版本' },
  ...SKILL_VERSION_OPTIONS,
];

/**
 * 把已有版本列表合并成下拉选项：
 * - 已存在：label 与 Option 形态为「v3（已存在）」；
 * - 不存在但被占用过（如 v1 v2）：也作为兜底展示，label 仅版本号；
 * - 表单当前 value 尚未在列表里：额外追加「自定义」项。
 */
export function buildVersionOptions(
  existing: Array<{ version: string; status?: string }>,
  currentValue?: string,
): Option[] {
  const seen = new Set<string>();
  const options: Option[] = [];
  for (const item of existing) {
    if (seen.has(item.version)) continue;
    seen.add(item.version);
    const tag = item.status === 'ARCHIVED' ? '已归档' : '已存在';
    options.push({ value: item.version, label: `${item.version}（${tag}）` });
  }
  // 默认兜底：v1/v2/v3（仅当用户尚未自定义时给提示）
  for (const fallback of SKILL_VERSION_OPTIONS) {
    if (seen.has(fallback.value)) continue;
    seen.add(fallback.value);
    options.push(fallback);
  }
  if (currentValue && !seen.has(currentValue)) {
    options.unshift({ value: currentValue, label: `${currentValue}（自定义）` });
  }
  return options;
}

export const PAGE_SIZE_OPTIONS: NumberOption[] = [
  { value: 10, label: '每页 10 条' },
  { value: 20, label: '每页 20 条' },
  { value: 50, label: '每页 50 条' },
  { value: 100, label: '每页 100 条' },
];
