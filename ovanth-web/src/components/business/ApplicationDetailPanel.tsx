import { Button } from '@/components/ui/Button';
import { DescriptionList } from '@/components/ui/DescriptionList';
import { StatusTag } from '@/components/ui/StatusTag';
import { formatTime } from '@/lib/format';
import type { ApplicationDetail } from '@/services/applicationService';

export type ApplicationDetailPanelProps = {
  detail: ApplicationDetail | null;
  /** 重置令牌（重新签发）。 */
  onRotate?: (applicationId: string) => void;
  /** 吊销令牌（清空凭证）。 */
  onRevoke?: (applicationId: string) => void;
  /** 令牌操作进行中。 */
  busy?: boolean;
};

/** 业务线详情抽屉内容：注册信息 + 接入令牌状态与管控。 */
export function ApplicationDetailPanel({ detail, onRotate, onRevoke, busy }: ApplicationDetailPanelProps) {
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
          {
            label: '状态',
            value: (
              <StatusTag tone={detail.status === 'ACTIVE' ? 'success' : 'neutral'} size="sm" dot>
                {detail.status === 'ACTIVE' ? '启用' : '停用'}
              </StatusTag>
            ),
          },
          { label: '调用次数', value: <span className="tabular-nums">{detail.total}</span> },
          { label: '成功', value: <span className="tabular-nums text-success">{detail.success}</span> },
          { label: '失败', value: <span className="tabular-nums text-danger">{detail.failed}</span> },
          { label: 'Token 消耗', value: <span className="tabular-nums">{(detail.tokenPromptTokens + detail.tokenCompletionTokens).toLocaleString()}</span> },
          { label: '估算成本', value: <span className="tabular-nums">¥{(detail.tokenCostCent / 100).toFixed(2)}</span> },
          { label: '省下 Token（ROI）', value: <span className="tabular-nums text-success">{(detail.savedPromptTokens + detail.savedCompletionTokens).toLocaleString()}</span> },
          { label: '省下成本', value: <span className="tabular-nums text-success">¥{(detail.savedCostCent / 100).toFixed(2)}</span> },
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
        <h3 className="mb-2 text-sm font-semibold text-ink-700">接入令牌</h3>
        <div className="rounded border border-line bg-subtle px-3 py-3">
          <div className="flex items-center justify-between gap-3">
            <div className="flex items-center gap-2">
              <span className="text-sm text-ink-600">令牌状态</span>
              <StatusTag tone={detail.tokenActive ? 'success' : 'neutral'} size="sm">
                {detail.tokenActive ? '已签发' : '已吊销'}
              </StatusTag>
            </div>
            <div className="flex items-center gap-2">
              <Button
                variant="secondary"
                size="sm"
                loading={busy}
                onClick={() => onRotate?.(detail.applicationId)}
              >
                重置令牌
              </Button>
              <Button
                variant="ghost"
                size="sm"
                loading={busy}
                disabled={!detail.tokenActive}
                onClick={() => onRevoke?.(detail.applicationId)}
              >
                吊销令牌
              </Button>
            </div>
          </div>
          <p className="mt-2 text-xs text-ink-400">
            业务线每次调用 AI 能力须在 X-Application-Token 头携带令牌；吊销后该业务线调用将被拒绝，重置可重新签发。
          </p>
        </div>
      </div>
    </div>
  );
}
