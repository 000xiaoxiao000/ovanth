import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import type { TaskDetail, TaskItem } from '@/api';
import { Button } from '@/components/ui/Button';
import { Card } from '@/components/ui/Card';
import { SearchBar } from '@/components/ui/SearchBar';
import { Select } from '@/components/ui/Select';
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
import { confirmTask, getTask, listTasks } from '@/services/taskService';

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
    },
    [loadTask, setSearchParams],
  );

  return (
    <div>
      <TaskSummaryCards summary={summary} onSelectStatus={(status) => setTaskStatus(status)} />

      <div className="grid grid-cols-1 gap-4 xl:grid-cols-[minmax(0,1fr)_420px]">
        <Card
          title="任务列表"
          extra={
            <div className="flex items-center gap-2">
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
    </div>
  );
}
