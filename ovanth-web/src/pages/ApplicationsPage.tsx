import { useCallback, useEffect, useMemo, useState } from 'react';
import { Card } from '@/components/ui/Card';
import { ConfirmDialog } from '@/components/ui/ConfirmDialog';
import { Drawer } from '@/components/ui/Drawer';
import { LayersIcon, ListChecksIcon, CheckCircleIcon, CloseIcon, RefreshIcon } from '@/components/ui/icons';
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
  type DiscoverCandidate,
  deactivateApplication,
  discoverApplications,
  getApplication,
  listApplications,
  saveApplication,
} from '@/services/applicationService';

const EMPTY_FORM: ApplicationFormValue = {
  applicationId: '',
  name: '',
  description: '',
  owner: '',
  status: 'ACTIVE',
};

/** 业务线接入：哪些业务线接入了平台、接入了什么模型、使用情况。 */
export function ApplicationsPage() {
  const { ctx } = useConsole();
  const { notify } = useToast();
  const { register } = usePageRefresh();
  const { loading, run } = useAsyncAction();

  const [applications, setApplications] = useState<ApplicationSummary[]>([]);
  const [discoverCandidates, setDiscoverCandidates] = useState<DiscoverCandidate[]>([]);
  const [form, setForm] = useState<ApplicationFormValue>({ ...EMPTY_FORM });
  const [editingId, setEditingId] = useState<string | undefined>(undefined);
  const [detail, setDetail] = useState<ApplicationDetail | null>(null);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [confirmDeactivate, setConfirmDeactivate] = useState<ApplicationSummary | null>(null);

  const refresh = useCallback(async () => {
    await run(async () => {
      const data = await listApplications(ctx);
      setApplications(data);
    });
  }, [ctx, run]);

  const refreshDiscover = useCallback(async () => {
    await run(async () => {
      const data = await discoverApplications(ctx);
      setDiscoverCandidates(data);
    });
  }, [ctx, run]);

  useEffect(() => {
    void refresh();
    void refreshDiscover();
  }, [refresh, refreshDiscover]);

  useEffect(() => register(() => {
    void refresh();
    void refreshDiscover();
  }), [register, refresh, refreshDiscover]);

  const handleChange = useCallback((patch: Partial<ApplicationFormValue>) => {
    setForm((prev) => ({ ...prev, ...patch }));
  }, []);

  const handleSubmit = useCallback(async () => {
    if (!form.applicationId.trim() || !form.name.trim()) {
      notify('业务线 ID 与名称为必填', 'err');
      return;
    }
    await run(async () => {
      await saveApplication(ctx, { ...form, applicationId: form.applicationId.trim() });
      notify(editingId ? '业务线已更新' : '业务线已添加', 'ok');
      setForm({ ...EMPTY_FORM });
      setEditingId(undefined);
      await refresh();
      await refreshDiscover();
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
      await refreshDiscover();
      if (detail?.applicationId === target.applicationId) {
        setDrawerOpen(false);
      }
    });
  }, [ctx, detail, notify, run, refresh, refreshDiscover, confirmDeactivate]);

  const summary = useMemo(
    () => ({
      count: applications.length,
      total: applications.reduce((sum, item) => sum + item.total, 0),
      success: applications.reduce((sum, item) => sum + item.success, 0),
      failed: applications.reduce((sum, item) => sum + item.failed, 0),
    }),
    [applications],
  );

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
      <div className="mb-4 grid grid-cols-2 gap-3 xl:grid-cols-4">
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
      </div>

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
            discoverCandidates={discoverCandidates}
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
        <ApplicationDetailPanel detail={detail} />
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
    </div>
  );
}
