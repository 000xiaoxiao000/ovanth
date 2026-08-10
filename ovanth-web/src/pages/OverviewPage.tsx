import { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import type { CapabilitySummary, FileItem, ProviderItem, TaskItem } from '@/api';
import { Button } from '@/components/ui/Button';
import { Card } from '@/components/ui/Card';
import { StatCard } from '@/components/ui/StatCard';
import { StatusTag } from '@/components/ui/StatusTag';
import { CpuIcon, FolderIcon, RefreshIcon, SparklesIcon } from '@/components/ui/icons';
import { TaskTable } from '@/components/business/TaskTable';
import {
  TaskSummaryCards,
  buildTaskSummary,
} from '@/components/business/TaskSummaryCards';
import { TENANT_OPTIONS } from '@/constants/options';
import { useConsole } from '@/context/ConsoleContext';
import { usePageRefresh } from '@/context/PageRefreshContext';
import { useToast } from '@/context/ToastContext';
import { friendlyError, optionLabel } from '@/lib/format';
import { listFiles } from '@/services/fileService';
import { listProviders } from '@/services/platformService';
import { listSkills } from '@/services/skillService';
import { listTasks } from '@/services/taskService';

/** 总览：聚合展示任务、能力、文件、模型的关键指标。 */
export function OverviewPage() {
  const { ctx, health, tenantId } = useConsole();
  const { notify } = useToast();
  const { register } = usePageRefresh();
  const navigate = useNavigate();

  const [tasks, setTasks] = useState<TaskItem[]>([]);
  const [skills, setSkills] = useState<CapabilitySummary[]>([]);
  const [files, setFiles] = useState<FileItem[]>([]);
  const [providers, setProviders] = useState<ProviderItem[]>([]);
  const [loading, setLoading] = useState<boolean>(false);

  const refreshAll = useCallback(async () => {
    setLoading(true);
    const [taskResult, skillResult, fileResult, providerResult] = await Promise.allSettled([
      listTasks(ctx, '', 200),
      listSkills(ctx),
      listFiles(ctx),
      listProviders(ctx),
    ]);
    setTasks(taskResult.status === 'fulfilled' ? taskResult.value : []);
    setSkills(skillResult.status === 'fulfilled' ? skillResult.value : []);
    setFiles(fileResult.status === 'fulfilled' ? fileResult.value : []);
    setProviders(providerResult.status === 'fulfilled' ? providerResult.value : []);
    setLoading(false);

    // 聚合页只提示一次，避免四个接口同时失败刷屏
    const failed = [taskResult, skillResult, fileResult, providerResult].find(
      (item) => item.status === 'rejected',
    );
    if (failed && failed.status === 'rejected') {
      notify(friendlyError(failed.reason), 'err');
    }
  }, [ctx, notify]);

  useEffect(() => {
    void refreshAll();
  }, [refreshAll]);

  useEffect(() => register(() => refreshAll()), [register, refreshAll]);

  const summary = useMemo(() => buildTaskSummary(tasks), [tasks]);
  const recentTasks = useMemo(() => tasks.slice(0, 8), [tasks]);
  const enabledSkills = useMemo(() => skills.filter((item) => item.enabled).length, [skills]);
  const enabledFiles = useMemo(() => files.filter((item) => item.enabled).length, [files]);
  const defaultProvider = useMemo(
    () => providers.find((item) => item.defaultProvider),
    [providers],
  );

  return (
    <div>
      <TaskSummaryCards summary={summary} />

      <div className="mb-4 grid grid-cols-1 gap-3 md:grid-cols-3">
        <StatCard
          label="业务能力"
          value={skills.length}
          hint={`启用中 ${enabledSkills} 个`}
          tone="info"
          icon={<SparklesIcon size={16} />}
          onClick={() => navigate('/skills')}
        />
        <StatCard
          label="文件资产"
          value={files.length}
          hint={`启用中 ${enabledFiles} 个`}
          tone="neutral"
          icon={<FolderIcon size={16} />}
          onClick={() => navigate('/files')}
        />
        <StatCard
          label="模型服务"
          value={providers.length}
          hint={defaultProvider ? `当前 ${defaultProvider.name}` : '尚未设置默认模型'}
          tone="neutral"
          icon={<CpuIcon size={16} />}
          onClick={() => navigate('/providers')}
        />
      </div>

      <div className="grid grid-cols-1 gap-4 xl:grid-cols-[minmax(0,1fr)_360px]">
        <Card
          title="最近任务"
          extra={
            <div className="flex items-center gap-2">
              <Button
                variant="secondary"
                size="sm"
                icon={<RefreshIcon size={14} />}
                loading={loading}
                onClick={() => void refreshAll()}
              >
                刷新
              </Button>
              <Button variant="ghost" size="sm" onClick={() => navigate('/tasks')}>
                查看全部
              </Button>
            </div>
          }
        >
          <TaskTable
            rows={recentTasks}
            loading={loading && !tasks.length}
            onView={(taskId) => navigate(`/tasks?taskId=${encodeURIComponent(taskId)}`)}
            onConfirm={(taskId) => navigate(`/tasks?taskId=${encodeURIComponent(taskId)}`)}
          />
        </Card>

        <Card title="运行状态" className="xl:self-start">
          <ul className="flex flex-col gap-3">
            <li className="flex items-center justify-between gap-3">
              <span className="text-base text-ink-500">平台服务</span>
              <StatusTag
                tone={health === '正常' ? 'success' : health === '异常' ? 'danger' : 'neutral'}
                size="sm"
                dot
              >
                {health === '正常' || health === '异常' ? health : '检测中'}
              </StatusTag>
            </li>
            <li className="flex items-center justify-between gap-3">
              <span className="text-base text-ink-500">当前空间</span>
              <span className="text-base text-ink-900">{optionLabel(TENANT_OPTIONS, tenantId)}</span>
            </li>
            <li className="flex items-center justify-between gap-3">
              <span className="text-base text-ink-500">接口地址</span>
              <span className="max-w-[190px] truncate font-mono text-sm text-ink-700" title={ctx.apiBase}>
                {ctx.apiBase}
              </span>
            </li>
            <li className="flex items-center justify-between gap-3">
              <span className="text-base text-ink-500">控制口令</span>
              <StatusTag tone={ctx.token ? 'success' : 'warning'} size="sm">
                {ctx.token ? '已配置' : '未配置'}
              </StatusTag>
            </li>
          </ul>
        </Card>
      </div>
    </div>
  );
}
