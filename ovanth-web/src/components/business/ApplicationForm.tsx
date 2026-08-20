import { Button } from '@/components/ui/Button';
import { Field } from '@/components/ui/Field';
import { Input } from '@/components/ui/Input';
import { Select } from '@/components/ui/Select';
import { Textarea } from '@/components/ui/Textarea';
import { LayersIcon } from '@/components/ui/icons';
import {
  APPLICATION_STATUS_OPTIONS,
  type ApplicationFormValue,
  type DiscoverCandidate,
} from '@/services/applicationService';

export type ApplicationFormProps = {
  value: ApplicationFormValue;
  onChange: (patch: Partial<ApplicationFormValue>) => void;
  onSubmit: () => void;
  submitting?: boolean;
  /** 当前编辑的业务线 ID（存在表示编辑已有记录）。 */
  editingId?: string;
  /** 新增时可自动发现的业务线候选。 */
  discoverCandidates?: DiscoverCandidate[];
};

/** 业务线接入表单。字段与原实现收敛到：业务线 ID / 名称 / 负责人 / 描述 / 状态。 */
export function ApplicationForm({
  value,
  onChange,
  onSubmit,
  submitting = false,
  editingId,
  discoverCandidates = [],
}: ApplicationFormProps) {
  const isNew = !editingId;

  const handleSelectApplicationId = (applicationId: string) => {
    const candidate = discoverCandidates.find((item) => item.applicationId === applicationId);
    const patch: Partial<ApplicationFormValue> = { applicationId };
    if (isNew && (!value.name.trim() || candidate)) {
      patch.name = applicationId;
    }
    onChange(patch);
  };

  return (
    <div className="flex flex-col gap-4">
      <Field
        label="业务线 ID"
        required
        hint="请求头 X-Application-Id 使用的标识，如 yourApplicationId；创建后不可修改"
      >
        {isNew && discoverCandidates.length > 0 ? (
          <Select
            value={value.applicationId}
            onChange={(event) => handleSelectApplicationId(event.target.value)}
          >
            <option value="">请选择已识别的业务线</option>
            {discoverCandidates.map((item) => (
              <option key={item.applicationId} value={item.applicationId}>
                {item.applicationId} {item.total > 0 ? `（已调用 ${item.total} 次）` : ''}
              </option>
            ))}
          </Select>
        ) : (
          <Input
            value={value.applicationId}
            onChange={(event) => onChange({ applicationId: event.target.value })}
            placeholder="yourApplicationId"
            prefixIcon={<LayersIcon size={16} />}
            disabled={Boolean(editingId)}
          />
        )}
      </Field>

      <Field label="名称" required>
        <Input
          value={value.name}
          onChange={(event) => onChange({ name: event.target.value })}
          placeholder="示例业务线名称"
        />
      </Field>

      <Field label="负责人">
        <Input
          value={value.owner}
          onChange={(event) => onChange({ owner: event.target.value })}
          placeholder="团队 / 联系人"
        />
      </Field>

      <Field label="描述">
        <Textarea
          value={value.description}
          onChange={(event) => onChange({ description: event.target.value })}
          placeholder="该业务线接入平台的能力范围与用途"
          rows={3}
        />
      </Field>

      <Field label="状态">
        <Select
          value={value.status}
          onChange={(event) => onChange({ status: event.target.value as ApplicationFormValue['status'] })}
        >
          {APPLICATION_STATUS_OPTIONS.map((item) => (
            <option key={item.value} value={item.value}>
              {item.label}
            </option>
          ))}
        </Select>
      </Field>

      <div className="flex items-center justify-end border-t border-line pt-4">
        <Button variant="primary" loading={submitting} onClick={onSubmit}>
          {editingId ? '保存修改' : '添加业务线'}
        </Button>
      </div>
    </div>
  );
}
