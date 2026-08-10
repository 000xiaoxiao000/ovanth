import { forwardRef } from 'react';
import { Button } from '@/components/ui/Button';
import { Checkbox } from '@/components/ui/Checkbox';
import { Field } from '@/components/ui/Field';
import { Input } from '@/components/ui/Input';
import { Select } from '@/components/ui/Select';
import { Textarea } from '@/components/ui/Textarea';
import {
  SKILL_TYPE_OPTIONS,
  SKILL_VERSION_OPTIONS,
  type Option,
} from '@/constants/options';
import type { SkillFormValue } from '@/services/skillService';

export type SkillFormProps = {
  value: SkillFormValue;
  onChange: (patch: Partial<SkillFormValue>) => void;
  /** 选择能力下拉时触发（等价原 applySkillPreset） */
  onPresetChange: (skillKey: string) => void;
  onSubmit: () => void;
  skillOptions: Option[];
  submitting?: boolean;
};

/**
 * 新增 / 编辑能力表单（重构后：主档元信息 + 版本内容，按类型差异化校验）。
 * TOOL 类型 tool_policy 需为含 tools 数组的 JSON；FLOW 类型 flow_config 需为合法 JSON。
 * 通过 forwardRef 暴露容器节点，供「编辑」时 scrollIntoView 定位。
 */
export const SkillForm = forwardRef<HTMLDivElement, SkillFormProps>(function SkillForm(
  { value, onChange, onPresetChange, onSubmit, skillOptions, submitting = false },
  ref,
) {
  const isFlow = value.skillType === 'FLOW';
  return (
    <div ref={ref} className="flex flex-col gap-3">
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
        <Field label="能力">
          <Select
            value={value.skillKey}
            onChange={(event) => onPresetChange(event.target.value)}
          >
            {skillOptions.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="能力名称">
          <Input
            value={value.skillName}
            placeholder="能力名称"
            onChange={(event) => onChange({ skillName: event.target.value })}
          />
        </Field>
        <Field label="能力用途">
          <Select
            value={value.skillType}
            onChange={(event) => onChange({ skillType: event.target.value })}
          >
            {SKILL_TYPE_OPTIONS.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="版本">
          <Select
            value={value.version}
            onChange={(event) => onChange({ version: event.target.value })}
          >
            {SKILL_VERSION_OPTIONS.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </Select>
        </Field>
      </div>

      <Field label="能力说明">
        <Input
          value={value.description}
          placeholder="能力说明"
          onChange={(event) => onChange({ description: event.target.value })}
        />
      </Field>

      <Field label="处理要求">
        <Textarea
          value={value.instruction}
          placeholder="处理要求"
          rows={5}
          onChange={(event) => onChange({ instruction: event.target.value })}
        />
      </Field>

      <Field
        label="工具策略 tool_policy（TOOL 类型必填）"
        hint={value.skillType === 'TOOL' ? '需为含 tools 数组的合法 JSON' : undefined}
      >
        <Textarea
          value={value.toolPolicy}
          placeholder='{"tools":[{"name":"query_asset"}]}'
          rows={3}
          onChange={(event) => onChange({ toolPolicy: event.target.value })}
        />
      </Field>

      {isFlow ? (
        <Field label="流程配置 flow_config（FLOW 类型必填）" hint="需为合法 JSON">
          <Textarea
            value={value.flowConfig}
            placeholder='{"steps":[]}'
            rows={3}
            onChange={(event) => onChange({ flowConfig: event.target.value })}
          />
        </Field>
      ) : null}

      <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
        <div className="flex flex-wrap items-center gap-4">
          <Checkbox
            label="启用"
            checked={value.enabled}
            onChange={(event) => onChange({ enabled: event.target.checked })}
          />
          <Checkbox
            label="保存后发布为当前版本"
            checked={value.defaultSkill}
            onChange={(event) => onChange({ defaultSkill: event.target.checked })}
          />
        </div>
        <Button onClick={onSubmit} loading={submitting}>
          保存能力
        </Button>
      </div>
    </div>
  );
});
