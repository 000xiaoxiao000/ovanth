import { Button } from '@/components/ui/Button';
import { Checkbox } from '@/components/ui/Checkbox';
import { Field } from '@/components/ui/Field';
import { Input } from '@/components/ui/Input';
import { Select } from '@/components/ui/Select';
import {
  MAX_TOKENS_OPTIONS,
  MODEL_PRESETS,
  MODEL_PROVIDER_OPTIONS,
  TEMPERATURE_OPTIONS,
  TIMEOUT_OPTIONS,
} from '@/constants/options';
import type { ProviderFormValue } from '@/services/platformService';

export type ProviderFormProps = {
  value: ProviderFormValue;
  onChange: (patch: Partial<ProviderFormValue>) => void;
  /** 选择模型预设，会同时回填名称 / 地址 / 模型 */
  onApplyPreset: (model: string) => void;
  onSubmit: () => void;
  submitting?: boolean;
};

/** 模型设置表单，字段与原实现一一对应。 */
export function ProviderForm({
  value,
  onChange,
  onApplyPreset,
  onSubmit,
  submitting = false,
}: ProviderFormProps) {
  return (
    <div className="flex flex-col gap-4">
      <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
        <Field label="模型">
          <Select value={value.model} onChange={(event) => onApplyPreset(event.target.value)}>
            {MODEL_PRESETS.map((item) => (
              <option key={item.value} value={item.model}>
                {item.label}
              </option>
            ))}
          </Select>
        </Field>

        <Field label="服务类型">
          <Select
            value={value.providerType}
            onChange={(event) => onChange({ providerType: event.target.value })}
          >
            {MODEL_PROVIDER_OPTIONS.map((item) => (
              <option key={item.value} value={item.value}>
                {item.label}
              </option>
            ))}
          </Select>
        </Field>
      </div>

      <Field label="服务地址">
        <Input
          value={value.baseUrl}
          onChange={(event) => onChange({ baseUrl: event.target.value })}
          placeholder="服务地址"
        />
      </Field>

      <Field label="访问密钥" hint="留空表示保持原值不变">
        <Input
          type="password"
          value={value.apiKey}
          onChange={(event) => onChange({ apiKey: event.target.value })}
          placeholder="访问密钥（留空保持原值）"
        />
      </Field>

      <div className="grid grid-cols-1 gap-4 md:grid-cols-3">
        <Field label="回复长度">
          <Select
            value={value.maxTokens}
            onChange={(event) => onChange({ maxTokens: Number(event.target.value) })}
          >
            {MAX_TOKENS_OPTIONS.map((item) => (
              <option key={item.value} value={item.value}>
                {item.label}
              </option>
            ))}
          </Select>
        </Field>

        <Field label="回答风格">
          <Select
            value={value.temperature}
            onChange={(event) => onChange({ temperature: Number(event.target.value) })}
          >
            {TEMPERATURE_OPTIONS.map((item) => (
              <option key={item.value} value={item.value}>
                {item.label}
              </option>
            ))}
          </Select>
        </Field>

        <Field label="等待时间">
          <Select
            value={value.timeoutSeconds}
            onChange={(event) => onChange({ timeoutSeconds: Number(event.target.value) })}
          >
            {TIMEOUT_OPTIONS.map((item) => (
              <option key={item.value} value={item.value}>
                {item.label}
              </option>
            ))}
          </Select>
        </Field>
      </div>

      <div className="flex flex-wrap items-center gap-4 border-t border-line pt-4">
        <Checkbox
          label="启用"
          checked={value.enabled}
          onChange={(event) => onChange({ enabled: event.target.checked })}
        />
        <Checkbox
          label="当前模型"
          checked={value.defaultProvider}
          onChange={(event) => onChange({ defaultProvider: event.target.checked })}
        />
        <Button className="ml-auto" variant="primary" loading={submitting} onClick={onSubmit}>
          保存设置
        </Button>
      </div>
    </div>
  );
}
