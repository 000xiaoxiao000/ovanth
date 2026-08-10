import { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import type { TaskDetail, TaskItem } from '@/api';
import { Button } from '@/components/ui/Button';
import { Card } from '@/components/ui/Card';
import { Drawer } from '@/components/ui/Drawer';
import { Input } from '@/components/ui/Input';
import { SearchBar } from '@/components/ui/SearchBar';
import { SearchIcon } from '@/components/ui/icons';
import { SessionTaskTable } from '@/components/business/SessionTaskTable';
import { TaskDetailPanel } from '@/components/business/TaskDetailPanel';
import { PAGE_SIZE_OPTIONS } from '@/constants/options';
import { useConsole } from '@/context/ConsoleContext';
import { usePageRefresh } from '@/context/PageRefreshContext';
import { useAsyncAction } from '@/hooks/useAsyncAction';
import { useListView } from '@/hooks/useListView';
import { getTask, listSessionTasks } from '@/services/taskService';

/** 会话历史：按会话编号查询任务链路。 */
export function SessionPage() {
  const { ctx } = useConsole();
  const { register } = usePageRefresh();
  const { loading, run } = useAsyncAction();
  const [searchParams, setSearchParams] = useSearchParams();

  const [sessionId, setSessionId] = useState<string>(() => searchParams.get('sessionId') || '');
  const [sessionTasks, setSessionTasks] = useState<TaskItem[]>([]);
  const [detail, setDetail] = useState<TaskDetail | null>(null);
  const [detailOpen, setDetailOpen] = useState<boolean>(false);

  const refreshSessionTasks = useCallback(async () => {
    if (!sessionId) return;
    await run(
      async () => {
        const data = await listSessionTasks(ctx, sessionId, 50);
        setSessionTasks(data);
      },
      // 与原实现一致：查询失败时清空列表
      { onError: () => setSessionTasks([]) },
    );
  }, [ctx, sessionId, run]);

  const handleQuery = useCallback(() => {
    setSearchParams(sessionId ? { sessionId } : {}, { replace: true });
    void refreshSessionTasks();
  }, [sessionId, setSearchParams, refreshSessionTasks]);

  // 顶栏「刷新」按钮
  useEffect(() => register(() => refreshSessionTasks()), [register, refreshSessionTasks]);

  // 深链带 sessionId 时自动查询一次
  useEffect(() => {
    if (!sessionId) return;
    void refreshSessionTasks();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [ctx]);

  const view = useListView<TaskItem>('session', sessionTasks, (item) => [
    item.taskId,
    item.intent,
    item.skillKey,
    item.skillVersion,
    item.status,
    item.createdAt,
    item.sessionId,
  ]);

  const handleView = useCallback(
    async (taskId: string) => {
      const data = await run(() => getTask(ctx, taskId));
      if (data) {
        setDetail(data);
        setDetailOpen(true);
      }
    },
    [ctx, run],
  );

  return (
    <>
      <Card title="按会话查看">
        <div className="mb-3 flex flex-wrap items-center gap-2">
          <div className="min-w-[240px] flex-1">
            <Input
              value={sessionId}
              onChange={(event) => setSessionId(event.target.value)}
              onKeyDown={(event) => {
                if (event.key === 'Enter') {
                  handleQuery();
                }
              }}
              placeholder="会话编号"
              prefixIcon={<SearchIcon size={14} />}
            />
          </div>
          <Button variant="primary" loading={loading} onClick={handleQuery}>
            查询历史
          </Button>
        </div>

        <SearchBar
          className="mb-3"
          value={view.state.search}
          onChange={(value) => view.setState({ search: value, page: 1 })}
          placeholder="搜索记录编号、场景、能力"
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

        <SessionTaskTable
          rows={view.items}
          loading={loading && !sessionTasks.length}
          onView={(taskId) => void handleView(taskId)}
          empty={sessionId ? '该会话暂无记录' : '输入会话编号后查询历史'}
        />
      </Card>

      <Drawer
        open={detailOpen}
        onClose={() => setDetailOpen(false)}
        title="记录详情"
        description={detail?.taskId}
        width={560}
      >
        <TaskDetailPanel detail={detail} />
      </Drawer>
    </>
  );
}
