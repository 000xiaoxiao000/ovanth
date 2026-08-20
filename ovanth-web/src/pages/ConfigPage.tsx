import { useCallback, useEffect, useMemo, useState } from 'react';
import { Button } from '@/components/ui/Button';
import { Card } from '@/components/ui/Card';
import { EmptyState } from '@/components/ui/EmptyState';
import { Field } from '@/components/ui/Field';
import { Input } from '@/components/ui/Input';
import { Modal } from '@/components/ui/Modal';
import { Select } from '@/components/ui/Select';
import { cn } from '@/lib/cn';
import {
  ActivityIcon,
  CheckCircleIcon,
  CpuIcon,
  FolderIcon,
  LayoutGridIcon,
  RefreshIcon,
} from '@/components/ui/icons';
import { ConfigOverview } from '@/components/business/ConfigOverview';
import { useConsole } from '@/context/ConsoleContext';
import { usePageRefresh } from '@/context/PageRefreshContext';
import { usePlatformData } from '@/context/PlatformDataContext';
import { useAsyncAction } from '@/hooks/useAsyncAction';
import { useToast } from '@/context/ToastContext';
import {
  CONNECTOR_SCHEMAS,
  defaultConnectorId,
  defaultDisplayName,
  upsertConnector,
  type ConnectorFieldDef,
  type ConnectorFormValue,
  type ConnectorTypeSchema,
} from '@/services/platformService';

// icons 名字 → 实际组件映射（schema 里只存字符串，便于序列化）
const CONNECTOR_ICONS: Record<
  ConnectorTypeSchema['iconName'],
  (p: { size?: number }) => JSX.Element
> = {
  FolderIcon,
  CheckCircleIcon,
  LayoutGridIcon,
  CpuIcon,
  ActivityIcon,
};

function emptyForm(type: ConnectorTypeSchema['value']): ConnectorFormValue {
  return {
    connectorId: defaultConnectorId(type),
    type,
    displayName: defaultDisplayName(type, CONNECTOR_SCHEMAS.find((s) => s.value === type)!.label),
    enabled: true,
    description: '',
    config: {},
    secret: {},
  };
}

/** 平台信息：查看当前生效配置与外部系统状态，并提供连接器的新建入口。 */
export function ConfigPage() {
  const { ctx } = useConsole();
  const { register } = usePageRefresh();
  const { loading, run } = useAsyncAction();
  const { notify } = useToast();
  const { config, providers, refreshConfig } = usePlatformData();

  const [open, setOpen] = useState(false);
  const [showAdvanced, setShowAdvanced] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [form, setForm] = useState<ConnectorFormValue>(emptyForm('JIRA'));
  // Git 凭证模式：token（PAT）/ basic（用户名+密码）。仅前端 UI 概念，后端按 secret 实际字段推理。
  const [gitAuthMode, setGitAuthMode] = useState<'token' | 'basic'>('token');

  const handleRefreshConfig = useCallback(async () => {
    await run(() => refreshConfig());
  }, [refreshConfig, run]);

  useEffect(() => {
    void handleRefreshConfig();
  }, [handleRefreshConfig]);

  useEffect(() => register(() => handleRefreshConfig()), [register, handleRefreshConfig]);

  const schema = useMemo(
    () => CONNECTOR_SCHEMAS.find((s) => s.value === form.type) ?? CONNECTOR_SCHEMAS[0],
    [form.type],
  );

  const patch = (p: Partial<ConnectorFormValue>) =>
    setForm((prev) => ({ ...prev, ...p }));

  const openCreateFor = (type: ConnectorFormValue['type']) => {
    setForm(emptyForm(type));
    setShowAdvanced(false);
    setGitAuthMode('token');
    setOpen(true);
  };

  const onSubmit = async () => {
    const configOut: Record<string, unknown> = {};
    schema.config.forEach((f) => {
      const v = (form.config[f.key] ?? '').trim();
      if (v) configOut[f.key] = v;
    });
    const secretOut: Record<string, unknown> = {};
    schema.secret.forEach((f) => {
      const v = (form.secret[f.key] ?? '').trim();
      if (v) secretOut[f.key] = v;
    });

    setSubmitting(true);
    try {
      await upsertConnector(ctx, {
        connectorId: form.connectorId.trim(),
        type: form.type,
        displayName: form.displayName.trim() || form.connectorId.trim(),
        config: configOut,
        secret: secretOut,
        enabled: form.enabled,
        description: form.description.trim() || undefined,
      });
      notify('连接器已保存', 'ok');
      setOpen(false);
      void refreshConfig();
    } catch (e) {
      notify('保存失败：' + (e instanceof Error ? e.message : String(e)), 'err');
    } finally {
      setSubmitting(false);
    }
  };

  // 已配置集合，用于卡片的"已添加"提示（按 type 计）
  const configuredByType = useMemo(() => {
    const m = new Map<string, number>();
    (config?.connectors ?? []).forEach((c) => m.set(c.type, (m.get(c.type) ?? 0) + 1));
    return m;
  }, [config?.connectors]);

  const renderField = (
    f: ConnectorFieldDef,
    bucket: 'config' | 'secret',
  ) => {
    const value = bucket === 'config' ? form.config[f.key] ?? '' : form.secret[f.key] ?? '';
    const onChange = (v: string) =>
      patch({
        [bucket]: { ...form[bucket], [f.key]: v },
      } as Partial<ConnectorFormValue>);

    if (f.kind === 'select' && f.options) {
      return (
        <Field key={f.key} label={f.label} required={f.required} hint={f.hint}>
          <Select
            value={value || f.options[0].value}
            onChange={(e) => onChange(e.target.value)}
          >
            {f.options.map((o) => (
              <option key={o.value} value={o.value}>
                {o.label}
              </option>
            ))}
          </Select>
        </Field>
      );
    }
    return (
      <Field key={f.key} label={f.label} required={f.required} hint={f.hint}>
        <Input
          type={f.secret ? 'password' : 'text'}
          value={value}
          onChange={(e) => onChange(e.target.value)}
          placeholder={f.placeholder}
        />
      </Field>
    );
  };

  // 切分字段为「常用（外露）」/「高级」
  const primaryConfig = schema.config.filter((f) => !f.advanced);
  const advancedConfig = schema.config.filter((f) => f.advanced);
  // Git 凭证按当前模式过滤：token 模式只显示 token，basic 模式只显示 username/password
  const effectiveSecret = useMemo(() => {
    if (form.type !== 'GIT') return schema.secret;
    return schema.secret.filter((f) =>
      gitAuthMode === 'token' ? !f.basicOnly : !!f.basicOnly,
    );
  }, [schema.secret, form.type, gitAuthMode]);
  const primarySecret = effectiveSecret.filter((f) => !f.advanced);
  const advancedSecret = effectiveSecret.filter((f) => f.advanced);

  // 表单必填项是否都已填，用于「保存」按钮的 disabled 态
  const requiredFieldsFilled = useMemo(() => {
    for (const f of schema.config) {
      if (f.required && !(form.config[f.key] ?? '').trim()) return false;
    }
    for (const f of schema.secret) {
      if (f.required && !(form.secret[f.key] ?? '').trim()) return false;
    }
    return true;
  }, [schema, form.config, form.secret]);

  return (
    <div className="grid grid-cols-1 gap-4 xl:grid-cols-2">
      <Card
        title="平台信息"
        extra={
          <Button
            variant="secondary"
            size="sm"
            icon={<RefreshIcon size={14} />}
            loading={loading}
            onClick={() => void handleRefreshConfig()}
          >
            刷新
          </Button>
        }
      >
        <ConfigOverview config={config} hasProvider={providers.length > 0} />
      </Card>

      <Card
        title="外部系统"
        className="xl:self-start"
        extra={
          <Button
            variant="secondary"
            size="sm"
            icon={<RefreshIcon size={14} />}
            loading={loading}
            onClick={() => void handleRefreshConfig()}
          >
            刷新
          </Button>
        }
      >
        <p className="mb-4 text-base text-ink-700">
          连接器由 ovanth 统一托管，业务线无需保存任何外部平台的密钥。点下方卡片，按提示填最少必要信息即可。
        </p>

        {/* 已配置的连接器 */}
        {config?.connectors && config.connectors.length > 0 && (
          <div className="mb-4">
            <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-ink-500">
              已添加
            </p>
            <ul className="flex flex-col gap-2">
              {config.connectors.map((c) => {
                const meta = CONNECTOR_SCHEMAS.find((s) => s.value === c.type);
                const Icon = meta ? CONNECTOR_ICONS[meta.iconName] : FolderIcon;
                return (
                  <li
                    key={c.connectorId}
                    className="flex items-center justify-between gap-3 rounded-md border border-line px-3 py-2.5"
                  >
                    <div className="flex min-w-0 flex-1 items-center gap-3">
                      <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-md bg-subtle text-ink-700">
                        <Icon size={16} />
                      </span>
                      <div className="min-w-0 flex-1">
                        <div className="flex items-center gap-2 text-sm font-medium text-ink-900">
                          <span className="truncate">{c.displayName || c.connectorId}</span>
                          <span className="shrink-0 rounded bg-subtle px-2 py-0.5 text-xs text-ink-500">
                            {c.type}
                          </span>
                        </div>
                        <div className="truncate text-xs text-ink-500">ID：{c.connectorId}</div>
                      </div>
                    </div>
                    <span
                      className={cn(
                        'shrink-0 rounded-full px-2 py-0.5 text-xs font-semibold',
                        c.enabled
                          ? 'bg-success/10 text-success'
                          : 'bg-line-soft text-ink-500',
                      )}
                    >
                      {c.enabled ? '已启用' : '已停用'}
                    </span>
                  </li>
                );
              })}
            </ul>
          </div>
        )}

        {/* 可添加的卡片网格 */}
        <div>
          <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-ink-500">
            可添加
          </p>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 xl:grid-cols-3">
            {CONNECTOR_SCHEMAS.map((s) => {
              const Icon = CONNECTOR_ICONS[s.iconName];
              const count = configuredByType.get(s.value) ?? 0;
              return (
                <button
                  key={s.value}
                  type="button"
                  onClick={() => openCreateFor(s.value)}
                  className="group flex flex-col gap-2 rounded-lg border border-line bg-surface p-3 text-left transition hover:border-brand hover:shadow-sm"
                >
                  <div className="flex items-center justify-between">
                    <span className="flex h-9 w-9 items-center justify-center rounded-md bg-brand/10 text-brand">
                      <Icon size={18} />
                    </span>
                    <span className="flex h-7 w-7 items-center justify-center rounded-full border border-line text-ink-500 transition group-hover:border-brand group-hover:bg-brand group-hover:text-white">
                      +
                    </span>
                  </div>
                  <div>
                    <div className="text-sm font-semibold text-ink-900">{s.label}</div>
                    <p className="mt-1 line-clamp-2 text-xs leading-relaxed text-ink-500">
                      {s.description}
                    </p>
                  </div>
                  {count > 0 ? (
                    <span className="self-start rounded-full bg-line-soft px-2 py-0.5 text-[10px] text-ink-500">
                      已添加 {count} 个
                    </span>
                  ) : null}
                </button>
              );
            })}
          </div>
        </div>

        {!config?.connectors.length ? (
          <EmptyState
            title="还没有连接器"
            description="点上方卡片，按提示填站点地址与 API Token 即可。"
            compact
          />
        ) : null}
      </Card>

      <Modal
        open={open}
        onClose={() => {
          if (!submitting) setOpen(false);
        }}
        title={`添加 ${schema.label} 连接器`}
        description={schema.description}
        size="md"
        footer={
          <>
            <label className="flex flex-1 cursor-pointer items-center gap-2 text-sm text-ink-700">
              <input
                type="checkbox"
                className="h-4 w-4 rounded border-line text-brand"
                checked={form.enabled}
                onChange={(e) => patch({ enabled: e.target.checked })}
              />
              保存后启用
            </label>
            <Button
              variant="secondary"
              onClick={() => setOpen(false)}
              disabled={submitting}
            >
              取消
            </Button>
            <Button
              variant="primary"
              onClick={() => void onSubmit()}
              loading={submitting}
              disabled={!requiredFieldsFilled}
            >
              保存
            </Button>
          </>
        }
      >
        <div className="flex flex-col gap-3">
          {/* Git 认证方式切换：token（PAT）/ 用户名+密码（Basic Auth） */}
          {form.type === 'GIT' && (
            <Field label="认证方式" hint="GitHub 推荐用访问令牌；GitLab 支持用户名+密码">
              <Select
                value={gitAuthMode}
                onChange={(e) => {
                  const mode = e.target.value as 'token' | 'basic';
                  setGitAuthMode(mode);
                  patch({ secret: {} }); // 切模式时清空凭证，避免两种混填
                }}
              >
                <option value="token">访问令牌（PAT）</option>
                <option value="basic">用户名 + 密码</option>
              </Select>
            </Field>
          )}

          {/* 配置信息：仅必填字段 */}
          {primaryConfig.length > 0 && (
            <div className="grid grid-cols-1 gap-3">
              {primaryConfig.map((f) => renderField(f, 'config'))}
            </div>
          )}

          {/* 凭证：仅必填字段 */}
          {primarySecret.length > 0 && (
            <div className="grid grid-cols-1 gap-3">
              {primarySecret.map((f) => renderField(f, 'secret'))}
            </div>
          )}

          {/* 高级设置折叠：视觉降级为小字链接，避免跟必填区抢眼。 */}
          {(advancedConfig.length > 0 ||
            advancedSecret.length > 0) && (
            <div className="pt-1">
              <button
                type="button"
                onClick={() => setShowAdvanced((v) => !v)}
                className="flex items-center gap-1 text-xs text-ink-500 hover:text-ink-700"
              >
                <span
                  className={cn(
                    'inline-block transition-transform',
                    showAdvanced ? 'rotate-90' : '',
                  )}
                >
                  ▸
                </span>
                <span>高级选项</span>
                <span className="text-ink-400">
                  （自建平台 / 备注用，按需展开）
                </span>
              </button>
              {showAdvanced && (
                <div className="mt-3 flex flex-col gap-3 rounded-md border border-line bg-canvas p-3">
                  <Field label="连接器 ID" hint="租户内唯一逻辑名。系统已按 type+日期生成，通常不用改">
                    <Input
                      value={form.connectorId}
                      onChange={(e) => patch({ connectorId: e.target.value })}
                    />
                  </Field>
                  <Field label="显示名" hint="列表里展示的名称">
                    <Input
                      value={form.displayName}
                      onChange={(e) => patch({ displayName: e.target.value })}
                    />
                  </Field>
                  {advancedConfig.map((f) => renderField(f, 'config'))}
                  {advancedSecret.map((f) => renderField(f, 'secret'))}
                  <Field label="描述" hint="可选，便于团队识别用途">
                    <Input
                      value={form.description}
                      onChange={(e) => patch({ description: e.target.value })}
                      placeholder="如 主线需求数据源"
                    />
                  </Field>
                </div>
              )}
            </div>
          )}
        </div>
      </Modal>
    </div>
  );
}