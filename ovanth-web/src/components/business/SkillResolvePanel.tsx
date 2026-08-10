import type { SkillResolveResponse } from '@/api';
import { Button } from '@/components/ui/Button';
import { CodeBlock } from '@/components/ui/CodeBlock';
import { Field } from '@/components/ui/Field';
import { Select } from '@/components/ui/Select';
import {
  APPLICATION_OPTIONS,
  INTENT_OPTIONS,
  SKILL_RESOLVE_VERSION_OPTIONS,
  type Option,
} from '@/constants/options';
import { pretty } from '@/lib/format';
import type { SkillResolveForm } from '@/services/skillService';

export type SkillResolvePanelProps = {
  form: SkillResolveForm;
  onChange: (patch: Partial<SkillResolveForm>) => void;
  onResolve: () => void;
  result: SkillResolveResponse | null;
  skillOptions: Option[];
  loading?: boolean;
};

/** 能力匹配：业务 / 场景 / 能力 / 版本 四个选择器 + 匹配结果。 */
export function SkillResolvePanel({
  form,
  onChange,
  onResolve,
  result,
  skillOptions,
  loading = false,
}: SkillResolvePanelProps) {
  return (
    <div className="flex flex-col gap-3">
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
        <Field label="业务">
          <Select
            value={form.applicationId}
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
            value={form.intent}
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
            value={form.skillKey}
            onChange={(event) => onChange({ skillKey: event.target.value })}
          >
            <option value="">自动选择能力</option>
            {skillOptions.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="版本">
          <Select
            value={form.skillVersion}
            onChange={(event) => onChange({ skillVersion: event.target.value })}
          >
            {SKILL_RESOLVE_VERSION_OPTIONS.map((option) => (
              <option key={option.value || 'current'} value={option.value}>
                {option.label}
              </option>
            ))}
          </Select>
        </Field>
      </div>

      <div className="flex justify-end">
        <Button onClick={onResolve} loading={loading}>
          匹配
        </Button>
      </div>

      {result ? <CodeBlock content={pretty(result)} copyable maxHeight={260} /> : null}
    </div>
  );
}
