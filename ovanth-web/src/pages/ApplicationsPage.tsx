import { useCallback, useEffect, useMemo, useState } from 'react';
import { Card } from '@/components/ui/Card';
import { ConfirmDialog } from '@/components/ui/ConfirmDialog';
import { Drawer } from '@/components/ui/Drawer';
import { LayersIcon, ListChecksIcon, CheckCircleIcon, CloseIcon, RefreshIcon, CopyIcon, CpuIcon } from '@/components/ui/icons';
import { SearchBar } from '@/components/ui/SearchBar';
import { StatCard } from '@/components/ui/StatCard';
import { Button } from '@/components/ui/Button';
import { ApplicationForm } from '@/components/business/ApplicationForm';
import { ApplicationTable } from '@/components/business/ApplicationTable';
import { ApplicationDetailPanel } from '@/components/business/ApplicationDetailPanel';
import { PAGE_SIZE_OPTIONS } from '@/constants/options';
import { useConsole } from '@/context/ConsoleContext';
import { usePageRefresh } from '@/context/PageRefreshContext';
import { useToast } from '@/context/ToastContext';
import { useAsyncAction } from '@/hooks/useAsyncAction';
import { useListView } from '@/hooks/useListView';
import {
  type ApplicationDetail,
  type ApplicationFormValue,
  type ApplicationSummary,
  type ApplicationSavingsTotal,
  type PlatformConfig,
  deactivateApplication,
  getApplication,
  getPlatformConfig,
  listApplicationSavings,
  listApplications,
  revokeApplicationToken,
  rotateApplicationToken,
  saveApplication,
} from '@/services/applicationService';

const EMPTY_FORM: ApplicationFormValue = {
  applicationId: '',
  name: '',
  description: '',
  owner: '',
  status: 'ACTIVE',
};

const LEVER_LABELS: Record<string, string> = {
  CACHE_HIT: '结果/语义缓存',
  MODEL_ROUTING: '模型分级路由',
  CONTEXT_TRIM: '上下文裁剪',
};

function leverLabel(lever: string): string {
  return LEVER_LABELS[lever] ?? lever;
}

/** 业务线接入：哪些业务线接入了平台、使用情况，以及令牌管控。 */
export function ApplicationsPage() {
  const { ctx } = useConsole();
  const { notify } = useToast();
  const { register } = usePageRefresh();
  const { loading, run } = useAsyncAction();

  const [applications, setApplications] = useState<ApplicationSummary[]>([]);
  const [savings, setSavings] = useState<ApplicationSavingsTotal[]>([]);
  const [accessMode, setAccessMode] = useState<string>('STRICT');
  const [form, setForm] = useState<ApplicationFormValue>({ ...EMPTY_FORM });
  const [editingId, setEditingId] = useState<string | undefined>(undefined);
  const [detail, setDetail] = useState<ApplicationDetail | null>(null);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [confirmDeactivate, setConfirmDeactivate] = useState<ApplicationSummary | null>(null);
  const [revealedToken, setRevealedToken] = useState<string | null>(null);
  const [tokenBusy, setTokenBusy] = useState(false);

  const refresh = useCallback(async () => {
    await run(async () => {
      const [data, savingsData, cfg] = await Promise.all([
        listApplications(ctx),
        listApplicationSavings(ctx),
        getPlatformConfig(ctx).catch(() => ({ accessMode: 'STRICT' })),
      ]);
      setApplications(data);
      setSavings(savingsData);
      setAccessMode(cfg.accessMode);
    });
  }, [ctx, run]);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  useEffect(() => register(() => {
    void refresh();
  }), [register, refresh]);

  const handleChange = useCallback((patch: Partial<ApplicationFormValue>) => {
    setForm((prev) => ({ ...prev, ...patch }));
  }, []);

  const handleSubmit = useCallback(async () => {
    if (!form.applicationId.trim() || !form.name.trim()) {
      notify('业务线 ID 与名称为必填', 'err');
      return;
    }
    await run(async () => {
      const result = await saveApplication(ctx, { ...form, applicationId: form.applicationId.trim() });
      notify(editingId ? '业务线已更新' : '业务线已添加', 'ok');
      if (result.token) {
        setRevealedToken(result.token);
      }
      setForm({ ...EMPTY_FORM });
      setEditingId(undefined);
      await refresh();
    });
  }, [ctx, form, editingId, notify, run, refresh]);

  const openDetail = useCallback(
    async (row: ApplicationSummary) => {
      const data = await run(() => getApplication(ctx, row.applicationId));
      if (data) {
        setDetail(data);
        setDrawerOpen(true);
      }
    },
    [ctx, run],
  );

  const handleDeactivate = useCallback(async () => {
    if (!confirmDeactivate) {
      return;
    }
    const target = confirmDeactivate;
    await run(async () => {
      await deactivateApplication(ctx, target.applicationId);
      notify('业务线已停用', 'ok');
      setConfirmDeactivate(null);
      await refresh();
      if (detail?.applicationId === target.applicationId) {
        setDrawerOpen(false);
      }
    });
  }, [ctx, detail, notify, run, refresh, confirmDeactivate]);

  const handleRotate = useCallback(async (applicationId: string) => {
    setTokenBusy(true);
    try {
      const { token } = await rotateApplicationToken(ctx, applicationId);
      setRevealedToken(token);
      notify('令牌已重置', 'ok');
      const data = await getApplication(ctx, applicationId);
      setDetail(data);
      await refresh();
    } catch (e) {
      notify('重置令牌失败', 'err');
    } finally {
      setTokenBusy(false);
    }
  }, [ctx, notify, refresh]);

  const handleRevoke = useCallback(async (applicationId: string) => {
    setTokenBusy(true);
    try {
      await revokeApplicationToken(ctx, applicationId);
      notify('令牌已吊销，该业务线调用将被拒绝', 'ok');
      const data = await getApplication(ctx, applicationId);
      setDetail(data);
      await refresh();
    } catch (e) {
      notify('吊销令牌失败', 'err');
    } finally {
      setTokenBusy(false);
    }
  }, [ctx, notify, refresh]);

  const summary = useMemo(
    () => ({
      count: applications.length,
      total: applications.reduce((sum, item) => sum + item.total, 0),
      success: applications.reduce((sum, item) => sum + item.success, 0),
      failed: applications.reduce((sum, item) => sum + item.failed, 0),
      tokenTotal: applications.reduce((sum, item) => sum + item.tokenPromptTokens + item.tokenCompletionTokens, 0),
      costCent: applications.reduce((sum, item) => sum + item.tokenCostCent, 0),
      savedTotal: applications.reduce((sum, item) => sum + item.savedPromptTokens + item.savedCompletionTokens, 0),
      savedCostCent: applications.reduce((sum, item) => sum + item.savedCostCent, 0),
    }),
    [applications],
  );

  const savingsByLever = useMemo(() => {
    const map = new Map<string, ApplicationSavingsTotal>();
    for (const s of savings) {
      if (!s.lever) continue;
      const prev = map.get(s.lever) ?? { applicationId: null, lever: s.lever, savedPromptTokens: 0, savedCompletionTokens: 0, savedCostCent: 0, count: 0 };
      prev.savedPromptTokens += s.savedPromptTokens;
      prev.savedCompletionTokens += s.savedCompletionTokens;
      prev.savedCostCent += s.savedCostCent;
      prev.count += s.count;
      map.set(s.lever, prev);
    }
    return Array.from(map.values());
  }, [savings]);

  const accessModeLabel: Record<string, string> = {
    STRICT: '严格模式（未注册即拦截）',
    SANDBOX: '沙箱模式（限模型+配额）',
    PERMISSIVE: '宽松模式（放行仅计量）',
  };

  const view = useListView<ApplicationSummary>('applications', applications, (item) => [
    item.applicationId,
    item.name,
    item.owner,
    item.status,
    item.total,
    item.success,
    item.failed,
  ]);

  const handleEdit = useCallback((row: ApplicationSummary) => {
    setForm({
      applicationId: row.applicationId,
      name: row.name,
      owner: row.owner,
      description: detail?.applicationId === row.applicationId ? detail.description ?? '' : '',
      status: row.status === 'ACTIVE' ? 'ACTIVE' : 'INACTIVE',
    });
    setEditingId(row.applicationId);
    setDrawerOpen(false);
  }, [detail]);

  return (
    <div>
      <div className="mb-4 grid grid-cols-2 gap-3 xl:grid-cols-6">
        <StatCard
          label="接入业务线"
          value={summary.count}
          hint="已注册的业务线数量"
          tone="neutral"
          icon={<LayersIcon size={16} />}
        />
        <StatCard
          label="累计调用"
          value={summary.total}
          hint="所有业务线调用总量"
          tone="info"
          icon={<ListChecksIcon size={16} />}
        />
        <StatCard
          label="成功调用"
          value={summary.success}
          hint="执行成功的调用量"
          tone="success"
          icon={<CheckCircleIcon size={16} />}
        />
        <StatCard
          label="失败调用"
          value={summary.failed}
          hint="需要关注的异常调用"
          tone="danger"
          icon={<CloseIcon size={16} />}
        />
        <StatCard
          label="Token 消耗"
          value={summary.tokenTotal.toLocaleString()}
          hint={`估算成本 ¥${(summary.costCent / 100).toFixed(2)}`}
          tone="warning"
          icon={<CpuIcon size={16} />}
        />
        <StatCard
          label="省下 Token（ROI）"
          value={summary.savedTotal.toLocaleString()}
          hint={`省下约 ¥${(summary.savedCostCent / 100).toFixed(2)}`}
          tone="success"
          icon={<CheckCircleIcon size={16} />}
        />
      </div>

      <div className="mb-4 flex items-center gap-2 text-xs text-ink-500">
        <span className="font-medium text-ink-600">平台准入模式：</span>
        <span className="rounded-full bg-subtle px-2 py-0.5 font-medium text-ink-700">{accessMode}</span>
        <span>{accessModeLabel[accessMode] ?? ''}</span>
      </div>

      <Card title="省 token 杠杆战果（ROI）" className="mb-4">
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
          {savingsByLever.length === 0 ? (
            <p className="col-span-full text-sm text-ink-400">暂无节省记录，调用将在命中缓存 / 路由廉价模型 / 触发裁剪时累计。</p>
          ) : (
            savingsByLever.map((s) => (
              <div key={s.lever} className="rounded border border-line bg-subtle px-3 py-3">
                <div className="text-xs font-medium text-ink-500">{leverLabel(s.lever)}</div>
                <div className="mt-1 text-lg font-semibold tabular-nums text-ink-900">
                  {(s.savedPromptTokens + s.savedCompletionTokens).toLocaleString()}
                </div>
                <div className="text-xs text-ink-400">
                  省下约 ¥{(s.savedCostCent / 100).toFixed(2)} · {s.count} 次
                </div>
              </div>
            ))
          )}
        </div>
      </Card>

      <div className="grid grid-cols-1 gap-4 xl:grid-cols-[minmax(0,1fr)_minmax(420px,40%)]">
        <Card
          title="业务线列表"
          extra={
            <Button
              variant="secondary"
              size="sm"
              icon={<RefreshIcon size={14} />}
              loading={loading}
              onClick={() => void refresh()}
            >
              刷新列表
            </Button>
          }
        >
          <SearchBar
            className="mb-3"
            value={view.state.search}
            onChange={(value) => view.setState({ search: value, page: 1 })}
            placeholder="搜索业务线 ID、名称、负责人"
            pageSize={view.state.pageSize}
            onPageSizeChange={(size) => view.setState({ pageSize: size, page: 1 })}
            pageSizeOptions={PAGE_SIZE_OPTIONS}
            total={view.total}
            start={view.start}
            end={view.end}
            currentPage={view.currentPage}
            pageCount={view.pageCount}
            onPageChange={(page) => view.setState({ page })}
          />

          <ApplicationTable
            rows={view.items}
            loading={loading && !applications.length}
            onRowClick={(row) => void openDetail(row)}
            onDeactivate={(row) => setConfirmDeactivate(row)}
          />
        </Card>

        <Card title="新增 / 编辑业务线" className="xl:self-start">
          <ApplicationForm
            value={form}
            onChange={handleChange}
            onSubmit={() => void handleSubmit()}
            submitting={loading}
            editingId={editingId}
          />
          {editingId ? (
            <div className="mt-3 flex justify-end">
              <Button
                variant="ghost"
                size="sm"
                onClick={() => {
                  setForm({ ...EMPTY_FORM });
                  setEditingId(undefined);
                }}
              >
                取消编辑
              </Button>
            </div>
          ) : null}
        </Card>
      </div>

      <Drawer
        open={drawerOpen}
        onClose={() => setDrawerOpen(false)}
        title={detail ? detail.name : '业务线详情'}
        description={detail?.applicationId}
        width={560}
      >
        <ApplicationDetailPanel
          detail={detail}
          onRotate={handleRotate}
          onRevoke={handleRevoke}
          busy={tokenBusy}
        />
        {detail ? (
          <div className="mt-6 flex justify-end gap-2 border-t border-line pt-4">
            <Button variant="secondary" size="sm" onClick={() => handleEdit(detail)}>
              编辑
            </Button>
            {detail.status === 'ACTIVE' ? (
              <Button variant="ghost" size="sm" onClick={() => setConfirmDeactivate(detail)}>
                停用
              </Button>
            ) : null}
          </div>
        ) : null}
      </Drawer>

      <ConfirmDialog
        open={Boolean(confirmDeactivate)}
        title="停用业务线"
        description={`确定停用业务线「${confirmDeactivate?.name ?? ''}」吗？停用后该业务线将无法调用平台能力，已产生的调用记录仍保留。该操作可重新启用。`}
        confirmText="确定停用"
        tone="danger"
        loading={loading}
        onConfirm={() => void handleDeactivate()}
        onCancel={() => setConfirmDeactivate(null)}
      />

      {revealedToken ? (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4">
          <div className="w-full max-w-md rounded-lg bg-surface p-5 shadow-xl">
            <h3 className="mb-1 text-base font-semibold text-ink-900">接入令牌（请妥善保存）</h3>
            <p className="mb-3 text-xs text-ink-500">
              这是令牌唯一展示机会，业务线须在 X-Application-Token 头携带它才能调用平台。关闭后无法再次查看，可重置令牌重新签发。
            </p>
            <pre className="overflow-x-auto rounded border border-line bg-subtle p-3 font-mono text-xs text-ink-800">
              {revealedToken}
            </pre>
            <div className="mt-4 flex justify-end gap-2">
              <Button
                variant="secondary"
                size="sm"
                icon={<CopyIcon size={14} />}
                onClick={() => void navigator.clipboard?.writeText(revealedToken)}
              >
                复制
              </Button>
              <Button variant="primary" size="sm" onClick={() => setRevealedToken(null)}>
                我已保存
              </Button>
            </div>
          </div>
        </div>
      ) : null}
    </div>
  );
}
