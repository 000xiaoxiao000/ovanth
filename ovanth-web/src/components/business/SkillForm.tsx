import { forwardRef, useId } from 'react';
import { Button } from '@/components/ui/Button';
import { Checkbox } from '@/components/ui/Checkbox';
import { Field } from '@/components/ui/Field';
import { Input } from '@/components/ui/Input';
import { Select } from '@/components/ui/Select';
import { Textarea } from '@/components/ui/Textarea';
import {
  SKILL_TYPE_OPTIONS,
  buildVersionOptions,
  type Option,
} from '@/constants/options';
import type { CapabilityVersionSummary } from '@/api';
import type { SkillFormValue } from '@/services/skillService';

export type SkillFormProps = {
  value: SkillFormValue;
  onChange: (patch: Partial<SkillFormValue>) => void;
  /** 选择能力下拉时触发（等价原 applySkillPreset） */
  onPresetChange: (skillKey: string) => void;
  onSubmit: () => void;
  skillOptions: Option[];
  /** 当前能力已存在的版本列表（来自 versions 接口），用于动态生成版本下拉 */
  existingVersions?: CapabilityVersionSummary[];
  submitting?: boolean;
};

/**
 * 新增 / 编辑能力表单（重构后：主档元信息 + 版本内容，按类型差异化校验）。
 * TOOL 类型 tool_policy 需为含 tools 数组的 JSON；FLOW 类型 flow_config 需为合法 JSON。
 * 通过 forwardRef 暴露容器节点，供「编辑」时 scrollIntoView 定位。
 */
export const SkillForm = forwardRef<HTMLDivElement, SkillFormProps>(function SkillForm(
  { value, onChange, onPresetChange, onSubmit, skillOptions, existingVersions = [], submitting = false },
  ref,
) {
  const isFlow = value.skillType === 'FLOW';
  // 版本下拉：当前能力的已有版本（标"已存在"）+ v1/v2/v3 兜底；表单 value 不在列表里则加"自定义"项
  const versionOptions = buildVersionOptions(
    existingVersions.map((item) => ({ version: item.version, status: item.status })),
    value.version,
  );
  const versionListId = useId();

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
        <Field
          label="版本"
          hint="可直接下拉选择已有版本，或自由输入自定义版本号（如 v2.1、2025-08-10）"
        >
          {/* datalist + 普通 input：允许下拉选择已有版本，也允许自由输入 */}
          <Input
            value={value.version}
            placeholder="v1"
            list={versionListId}
            onChange={(event) => onChange({ version: event.target.value.trim() })}
          />
          <datalist id={versionListId}>
            {versionOptions.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </datalist>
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
