import { useEffect, useState } from 'react';
import { Button } from '@/components/ui/Button';
import { Field } from '@/components/ui/Field';
import { Input } from '@/components/ui/Input';
import { Modal } from '@/components/ui/Modal';
import { Select } from '@/components/ui/Select';
import { TENANT_OPTIONS } from '@/constants/options';
import { useConsole } from '@/context/ConsoleContext';
import { usePageRefresh } from '@/context/PageRefreshContext';
import { useToast } from '@/context/ToastContext';

export type SettingsDialogProps = {
  open: boolean;
  onClose: () => void;
};

/**
 * 连接设置弹窗：接口地址 / 控制口令 / 空间。
 * 等价原实现顶部 toolbar 的三个输入 + 「保存设置」按钮（保存后重新加载当前页）。
 */
export function SettingsDialog({ open, onClose }: SettingsDialogProps) {
  const { apiBase, token, tenantId, setApiBase, setToken, setTenantId, refreshHealth } = useConsole();
  const { refresh } = usePageRefresh();
  const { notify } = useToast();

  const [draftApiBase, setDraftApiBase] = useState<string>(apiBase);
  const [draftToken, setDraftToken] = useState<string>(token);
  const [draftTenantId, setDraftTenantId] = useState<string>(tenantId);

  // 每次打开时同步最新值，避免残留上一次未保存的草稿
  useEffect(() => {
    if (!open) return;
    setDraftApiBase(apiBase);
    setDraftToken(token);
    setDraftTenantId(tenantId);
  }, [open, apiBase, token, tenantId]);

  function handleSave() {
    setApiBase(draftApiBase);
    setToken(draftToken);
    setTenantId(draftTenantId);
    notify('设置已保存', 'ok');
    onClose();
    // 保存后刷新健康状态与当前页数据，等价原 reloadCurrentTab()
    window.setTimeout(() => {
      void refreshHealth();
      void refresh();
    }, 0);
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="连接设置"
      description="配置控制台访问平台服务所需的地址、口令与空间"
      size="md"
      footer={
        <div className="flex items-center justify-end gap-2">
          <Button variant="secondary" onClick={onClose}>
            取消
          </Button>
          <Button variant="primary" onClick={handleSave}>
            保存设置
          </Button>
        </div>
      }
    >
      <div className="flex flex-col gap-4">
        <Field label="接口地址" hint="留空使用默认代理地址 /api">
          <Input
            value={draftApiBase}
            onChange={(event) => setDraftApiBase(event.target.value)}
            placeholder="接口地址"
          />
        </Field>
        <Field label="控制口令" hint="可选，未设置口令的平台可留空">
          <Input
            type="password"
            value={draftToken}
            onChange={(event) => setDraftToken(event.target.value)}
            placeholder="控制口令（可选）"
          />
        </Field>
        <Field label="所属空间">
          <Select
            value={draftTenantId}
            onChange={(event) => setDraftTenantId(event.target.value)}
          >
            {TENANT_OPTIONS.map((item) => (
              <option key={item.value} value={item.value}>
                {item.label}
              </option>
            ))}
          </Select>
        </Field>
      </div>
    </Modal>
  );
}
