import { Button } from '@/components/ui/Button';
import { Checkbox } from '@/components/ui/Checkbox';
import { Field } from '@/components/ui/Field';
import { Input } from '@/components/ui/Input';
import { Select } from '@/components/ui/Select';
import { Textarea } from '@/components/ui/Textarea';
import { APPLICATION_OPTIONS, INTENT_OPTIONS, type Option } from '@/constants/options';
import type { BindingFormValue } from '@/services/skillService';

export type BindingFormProps = {
  value: BindingFormValue;
  onChange: (patch: Partial<BindingFormValue>) => void;
  onSubmit: () => void;
  skillOptions: Option[];
  submitting?: boolean;
};

/** 接入业务：把某个能力绑定到「业务 + 场景」上。 */
export function BindingForm({
  value,
  onChange,
  onSubmit,
  skillOptions,
  submitting = false,
}: BindingFormProps) {
  return (
    <div className="flex flex-col gap-3">
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        <Field label="业务">
          <Select
            value={value.applicationId}
            onChange={(event) => onChange({ applicationId: event.target.value })}
          >
            {APPLICATION_OPTIONS.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="场景">
          <Select
            value={value.intent}
            onChange={(event) => onChange({ intent: event.target.value })}
          >
            {INTENT_OPTIONS.map((option) => (
              <option key={option.value || 'auto'} value={option.value}>
                {option.label}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="能力">
          <Select
            value={value.skillKey}
            onChange={(event) => onChange({ skillKey: event.target.value })}
          >
            {skillOptions.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </Select>
        </Field>
      </div>

      <Field label="接入说明">
        <Textarea
          value={value.bindConfig}
          placeholder="绑定说明（可选）"
          rows={3}
          onChange={(event) => onChange({ bindConfig: event.target.value })}
        />
      </Field>

      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-4">
          <Checkbox
            label="启用"
            checked={value.enabled}
            onChange={(event) => onChange({ enabled: event.target.checked })}
          />
          <Field label="优先级（越小越优先）" className="w-36">
            <Input
              type="number"
              value={String(value.priority)}
              onChange={(event) =>
                onChange({ priority: Number(event.target.value) || 100 })
              }
            />
          </Field>
        </div>
        <Button onClick={onSubmit} loading={submitting}>
          保存绑定
        </Button>
      </div>
    </div>
  );
}
