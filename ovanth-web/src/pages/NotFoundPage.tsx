import { useNavigate } from 'react-router-dom';
import { Button } from '@/components/ui/Button';
import { EmptyState } from '@/components/ui/EmptyState';
import { InboxIcon } from '@/components/ui/icons';

/** 未匹配到路由时的兜底页面。 */
export function NotFoundPage() {
  const navigate = useNavigate();

  return (
    <div className="rounded-lg border border-line bg-surface py-16 shadow-card">
      <EmptyState
        icon={<InboxIcon size={22} />}
        title="页面不存在"
        description="请从左侧导航选择需要访问的功能"
        action={
          <Button variant="primary" onClick={() => navigate('/tasks')}>
            回到任务记录
          </Button>
        }
      />
    </div>
  );
}
