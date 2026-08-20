import { Chip } from '@/components/ui/Chip';
import { DescriptionList } from '@/components/ui/DescriptionList';
import { StatusTag } from '@/components/ui/StatusTag';
import { formatTime } from '@/lib/format';
import type { ApplicationDetail } from '@/services/applicationService';

export type ApplicationDetailPanelProps = {
  detail: ApplicationDetail | null;
};

/** 业务线详情抽屉内容：注册信息 + 可用模型（阶段 1 用租户可用模型列表近似）。 */
export function ApplicationDetailPanel({ detail }: ApplicationDetailPanelProps) {
  if (!detail) {
    return <p className="text-sm text-ink-400">暂无详情</p>;
  }

  return (
    <div className="flex flex-col gap-6">
      <DescriptionList
        items={[
          { label: '业务线 ID', value: <span className="font-mono">{detail.applicationId}</span> },
          { label: '名称', value: detail.name || '-' },
          { label: '负责人', value: detail.owner || '-' },
          { label: '状态', value: <StatusTag tone={detail.status === 'ACTIVE' ? 'success' : 'neutral'} size="sm" dot>{detail.status === 'ACTIVE' ? '启用' : '停用'}</StatusTag> },
          { label: '调用次数', value: <span className="tabular-nums">{detail.total}</span> },
          { label: '成功', value: <span className="tabular-nums text-success">{detail.success}</span> },
          { label: '失败', value: <span className="tabular-nums text-danger">{detail.failed}</span> },
          { label: '最近活跃', value: detail.lastActive ? formatTime(detail.lastActive) : '-' },
          {
            label: '描述',
            span: true,
            value: detail.description ? (
              <span className="whitespace-pre-wrap text-base text-ink-700">{detail.description}</span>
            ) : (
              '-'
            ),
          },
        ]}
      />

      <div>
        <h3 className="mb-2 text-sm font-semibold text-ink-700">可用模型</h3>
        {detail.availableModels.length ? (
          <div className="flex flex-col gap-2">
            {detail.availableModels.map((model) => (
              <div
                key={model.id}
                className="flex items-center justify-between gap-3 rounded border border-line bg-subtle px-3 py-2"
              >
                <div className="min-w-0">
                  <div className="flex items-center gap-2">
                    <span className="truncate font-medium text-ink-900">{model.name}</span>
                    {model.defaultProvider ? <Chip>当前</Chip> : null}
                  </div>
                  <div className="truncate font-mono text-xs text-ink-400">
                    {model.model} · {model.baseUrl}
                  </div>
                </div>
                <StatusTag tone={model.enabled ? 'success' : 'neutral'} size="sm">
                  {model.enabled ? '启用' : '停用'}
                </StatusTag>
              </div>
            ))}
          </div>
        ) : (
          <p className="text-sm text-ink-400">当前租户尚未配置可用模型</p>
        )}
      </div>
    </div>
  );
}
