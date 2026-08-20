import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import type { TaskDetail, TaskItem } from '@/api';
import { Button } from '@/components/ui/Button';
import { Card } from '@/components/ui/Card';
import { Modal } from '@/components/ui/Modal';
import { SearchBar } from '@/components/ui/SearchBar';
import { Select } from '@/components/ui/Select';
import { Switch } from '@/components/ui/Switch';
import { RefreshIcon } from '@/components/ui/icons';
import { TaskDetailPanel } from '@/components/business/TaskDetailPanel';
import { TaskTable } from '@/components/business/TaskTable';
import {
  TaskSummaryCards,
  buildTaskSummary,
} from '@/components/business/TaskSummaryCards';
import {
  APPLICATION_OPTIONS,
  INTENT_OPTIONS,
  PAGE_SIZE_OPTIONS,
  TASK_STATUS_OPTIONS,
} from '@/constants/options';
import { useConsole } from '@/context/ConsoleContext';
import { usePageRefresh } from '@/context/PageRefreshContext';
import { useToast } from '@/context/ToastContext';
import { useAsyncAction } from '@/hooks/useAsyncAction';
import { useListView } from '@/hooks/useListView';
import { optionLabel } from '@/lib/format';
import { confirmBatchByStatus, confirmTask, getTask, listTasks } from '@/services/taskService';

type AutoApprovalMode = 'off' | 'CONFIRMED' | 'REJECTED';

/** 自动审批轮询周期：开启「自动审批」后每 5 秒扫一次当前 DONE 任务并按方向批量处理。 */
const AUTO_APPROVAL_INTERVAL_MS = 5000;

/**
 * 自动审批开关的本地持久化：路由切出 TasksPage 再切回时组件会卸载，
 * 纯 useState 会归零。按租户维度存 localStorage，让开关状态在会话内保持。
 */
const autoApprovalStorageKey = (tenantId: string) => `ovanth.tasks.autoApproval.${tenantId || 'default'}`;

function readAutoApprovalMode(tenantId: string): AutoApprovalMode {
  try {
    const raw = window.localStorage.getItem(autoApprovalStorageKey(tenantId));
    if (raw === 'CONFIRMED' || raw === 'REJECTED' || raw === 'off') {
      return raw;
    }
  } catch {
    /* localStorage 不可用时忽略，退化为 off */
  }
  return 'off';
}

function writeAutoApprovalMode(tenantId: string, mode: AutoApprovalMode) {
  try {
    window.localStorage.setItem(autoApprovalStorageKey(tenantId), mode);
  } catch {
    /* 忽略写入失败 */
  }
}

/** 任务记录：列表 + 详情 + 人工确认。 */
export function TasksPage() {
  const { ctx } = useConsole();
  const { notify } = useToast();
  const { register } = usePageRefresh();
  const { loading, run } = useAsyncAction();
  const [searchParams, setSearchParams] = useSearchParams();

  const [taskStatus, setTaskStatus] = useState<string>('');
  const [tasks, setTasks] = useState<TaskItem[]>([]);
  const [taskDetail, setTaskDetail] = useState<TaskDetail | null>(null);
  const [detailModalOpen, setDetailModalOpen] = useState<boolean>(false);
  const [autoApprovalMode, setAutoApprovalMode] = useState<AutoApprovalMode>(() =>
    readAutoApprovalMode(ctx.tenantId),
  );
  const autoApprovalRunningRef = useRef(false);

  // 切换租户时同步读取该租户的开关状态（组件未卸载场景下保持正确）
  useEffect(() => {
    setAutoApprovalMode(readAutoApprovalMode(ctx.tenantId));
  }, [ctx.tenantId]);

  // 开关状态变化即持久化，避免路由切出后归零
  useEffect(() => {
    writeAutoApprovalMode(ctx.tenantId, autoApprovalMode);
  }, [autoApprovalMode, ctx.tenantId]);

  // 与原实现一致：refreshTasks 只在「当前没有选中详情」时自动加载第一条
  const taskDetailRef = useRef<TaskDetail | null>(null);
  useEffect(() => {
    taskDetailRef.current = taskDetail;
  }, [taskDetail]);

  const loadTask = useCallback(
    async (taskId: string) => {
      const data = await run(() => getTask(ctx, taskId));
      if (data) {
        setTaskDetail(data);
      }
    },
    [ctx, run],
  );

  const refreshTasks = useCallback(async () => {
    await run(async () => {
      const data = await listTasks(ctx, taskStatus, 200);
      setTasks(data);
      if (data.length && !taskDetailRef.current) {
        await loadTask(data[0].taskId);
      }
    });
  }, [ctx, taskStatus, run, loadTask]);

  const handleConfirm = useCallback(
    async (taskId: string, confirmed: boolean) => {
      await run(async () => {
        await confirmTask(ctx, taskId, confirmed);
        notify(confirmed ? '已通过' : '已驳回', 'ok');
        await refreshTasks();
        if (taskDetailRef.current?.taskId === taskId) {
          await loadTask(taskId);
        }
      });
    },
    [ctx, notify, refreshTasks, loadTask, run],
  );

  const handleConfirmBatchByStatus = useCallback(
    async (currentStatus: string, newStatus: string) => {
      const action = newStatus === 'CONFIRMED' ? '通过' : '驳回';
      const message = `确定要把当前租户下所有 ${currentStatus} 状态的任务批量${action}吗？此操作不可撤销。`;
      if (typeof window !== 'undefined' && !window.confirm(message)) {
        return;
      }
      await run(async () => {
        const result = await confirmBatchByStatus(ctx, currentStatus, newStatus);
        notify(`已批量${action} ${result.updated} 条任务`, 'ok');
        await refreshTasks();
        if (taskDetailRef.current) {
          await loadTask(taskDetailRef.current.taskId);
        }
      });
    },
    [ctx, notify, refreshTasks, loadTask, run],
  );

  /**
   * 自动审批：开关开启后定期把当前列表里的 DONE 任务按方向批量 confirm/reject。
   * 用 ref 守护防止并发重复跑；轮询期间用户可随时关闭。
   */
  const runAutoApproval = useCallback(async () => {
    if (autoApprovalMode === 'off') return;
    if (autoApprovalRunningRef.current) return;
    autoApprovalRunningRef.current = true;
    try {
      const result = await confirmBatchByStatus(ctx, 'DONE', autoApprovalMode);
      if (result.updated > 0) {
        const direction = autoApprovalMode === 'CONFIRMED' ? '已通过' : '已驳回';
        notify(`自动审批 ${result.updated} 条任务 → ${direction}`, 'ok');
        await refreshTasks();
        if (taskDetailRef.current) {
          await loadTask(taskDetailRef.current.taskId);
        }
      }
    } finally {
      autoApprovalRunningRef.current = false;
    }
  }, [autoApprovalMode, ctx, notify, refreshTasks, loadTask]);

  useEffect(() => {
    if (autoApprovalMode === 'off') return;
    void runAutoApproval();
    const handle = window.setInterval(() => {
      void runAutoApproval();
    }, AUTO_APPROVAL_INTERVAL_MS);
    return () => window.clearInterval(handle);
  }, [autoApprovalMode, runAutoApproval]);

  // 进入页面 / 状态筛选变化时拉取
  useEffect(() => {
    void refreshTasks();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [ctx, taskStatus]);

  // 顶栏「刷新」按钮
  useEffect(() => register(() => refreshTasks()), [register, refreshTasks]);

  // 深链：/tasks?taskId=xxx 直接打开对应详情
  const deepLinkTaskId = searchParams.get('taskId') || '';
  useEffect(() => {
    if (!deepLinkTaskId) return;
    void loadTask(deepLinkTaskId);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [deepLinkTaskId]);

  const summary = useMemo(() => buildTaskSummary(tasks), [tasks]);

  const view = useListView<TaskItem>('tasks', tasks, (item) => [
    item.taskId,
    item.applicationId,
    optionLabel(APPLICATION_OPTIONS, item.applicationId),
    item.intent,
    optionLabel(INTENT_OPTIONS, item.intent),
    item.skillKey,
    item.skillVersion,
    item.status,
    item.sessionId,
  ]);

  const handleView = useCallback(
    (taskId: string) => {
      setSearchParams({ taskId }, { replace: true });
      void loadTask(taskId);
      setDetailModalOpen(true);
    },
    [loadTask, setSearchParams],
  );

  return (
    <div>
      <TaskSummaryCards summary={summary} onSelectStatus={(status) => setTaskStatus(status)} />

      <div className="grid grid-cols-1 gap-4 xl:grid-cols-[minmax(0,1fr)_minmax(560px,42%)]">
        <Card
          title="任务列表"
          extra={
            <div className="flex flex-wrap items-center gap-3 whitespace-nowrap">
              <Select
                value={taskStatus}
                onChange={(event) => setTaskStatus(event.target.value)}
                wrapperClassName="w-[130px]"
              >
                {TASK_STATUS_OPTIONS.map((item) => (
                  <option key={item.value || 'all'} value={item.value}>
                    {item.label}
                  </option>
                ))}
              </Select>
              <span className="text-sm font-medium text-ink-700">自动审批</span>
              <Switch
                checked={autoApprovalMode !== 'off'}
                onChange={(checked) =>
                  setAutoApprovalMode(
                    checked
                      ? autoApprovalMode === 'off'
                        ? 'CONFIRMED'
                        : autoApprovalMode
                      : 'off',
                  )
                }
              />
              <Select
                value={autoApprovalMode === 'off' ? 'CONFIRMED' : autoApprovalMode}
                onChange={(event) => setAutoApprovalMode(event.target.value as AutoApprovalMode)}
                disabled={autoApprovalMode === 'off'}
                wrapperClassName="w-[88px]"
                className="disabled:text-ink-600 disabled:opacity-100"
              >
                <option value="CONFIRMED">通过</option>
                <option value="REJECTED">驳回</option>
              </Select>
              <Button
                variant="secondary"
                size="sm"
                icon={<RefreshIcon size={14} />}
                loading={loading}
                onClick={() => void refreshTasks()}
              >
                刷新列表
              </Button>
            </div>
          }
        >
          <SearchBar
            className="mb-3"
            value={view.state.search}
            onChange={(value) => view.setState({ search: value, page: 1 })}
            placeholder="搜索记录编号、业务、场景、能力"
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

          <TaskTable
            rows={view.items}
            loading={loading && !tasks.length}
            selectedTaskId={taskDetail?.taskId}
            onView={handleView}
            onConfirm={(taskId, confirmed) => void handleConfirm(taskId, confirmed)}
          />
        </Card>

        <Card title="记录详情" className="xl:sticky xl:top-[76px] xl:self-start">
          <TaskDetailPanel detail={taskDetail} />
        </Card>
      </div>

      <Modal
        open={detailModalOpen}
        onClose={() => setDetailModalOpen(false)}
        title="记录详情"
        description={taskDetail?.taskId}
        size="xl"
      >
        <TaskDetailPanel detail={taskDetail} maxHeight={560} />
      </Modal>
    </div>
  );
}
