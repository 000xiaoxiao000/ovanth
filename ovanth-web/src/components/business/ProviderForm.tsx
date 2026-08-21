import { useEffect, useRef, useState, type ChangeEvent } from 'react';
import { Button } from '@/components/ui/Button';
import { Checkbox } from '@/components/ui/Checkbox';
import { Field } from '@/components/ui/Field';
import { Input } from '@/components/ui/Input';
import { Select } from '@/components/ui/Select';
import {
  MAX_TOKENS_OPTIONS,
  PROVIDER_PRESETS,
  TEMPERATURE_OPTIONS,
  TIMEOUT_OPTIONS,
} from '@/constants/options';
import { EyeIcon, EyeOffIcon, KeyIcon } from '@/components/ui/icons';
import type { ProviderFormValue } from '@/services/platformService';

export type ProviderFormProps = {
  value: ProviderFormValue;
  /** 切换模型或保存完成后，重置密钥的显隐状态。 */
  secretResetKey?: string | number;
  onChange: (patch: Partial<ProviderFormValue>) => void;
  /** 选择提供商预设，会回填接口地址与 providerType。 */
  onSelectProvider: (providerKey: string) => void;
  onSubmit: () => void;
  submitting?: boolean;
  /** 用户主动查看已保存密钥时调用；不存在或未设置时返回 null。 */
  onRevealSecret?: () => Promise<string | null>;
};

/** 已保存密钥的占位显示，不会作为真实值提交。 */
const MASKED_API_KEY = '••••••••';

/** 带显隐切换的访问密钥输入框。 */
function SecretApiKeyInput({
  value,
  onChange,
  configured,
  resetKey,
  onReveal,
}: {
  value: string;
  onChange: (next: string) => void;
  configured: boolean;
  resetKey?: string | number;
  onReveal?: () => Promise<string | null>;
}) {
  const [show, setShow] = useState(false);
  const [isMasked, setIsMasked] = useState(configured && !value);
  const inputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    setIsMasked(configured && !value);
    setShow(false);
  }, [configured, value, resetKey]);

  /**
   * 已保存密钥但没有真实值时：
   * - 隐藏状态显示固定掩码圆点，避免看起来像未填。
   * - 显示状态把值清空，让 placeholder 提示“已保存密钥”，避免把掩码当真实密钥。
   */
  const displayValue = isMasked ? (show ? '' : MASKED_API_KEY) : value;
  const placeholder = configured ? '已保存密钥（留空保持原值）' : '访问密钥（留空保持原值）';

  const handleFocus = () => {
    if (isMasked && inputRef.current) {
      inputRef.current.select();
    }
  };

  const handleChange = (event: ChangeEvent<HTMLInputElement>) => {
    const raw = event.target.value;
    if (isMasked) {
      // 用户开始输入时，去掉占位符，剩下的作为新密钥
      const cleaned = raw.replace(new RegExp(MASKED_API_KEY, 'g'), '').replace(/•/g, '').trim();
      setIsMasked(false);
      onChange(cleaned);
      return;
    }
    onChange(raw);
  };

  const handleBlur = () => {
    if (configured && !value) {
      setIsMasked(true);
    }
  };

  return (
    <div className="relative w-full">
      <Input
        ref={inputRef}
        type={show ? 'text' : 'password'}
        value={displayValue}
        onChange={handleChange}
        onFocus={handleFocus}
        onBlur={handleBlur}
        placeholder={placeholder}
        prefixIcon={<KeyIcon size={16} />}
        wrapperClassName="w-full"
        className="pr-9"
      />
      <button
        type="button"
        onClick={async () => {
          if (isMasked && !value && onReveal) {
            const secret = await onReveal();
            if (secret !== null) {
              setIsMasked(false);
              onChange(secret);
              setShow(true);
            }
            return;
          }
          setShow((prev) => !prev);
        }}
        className="absolute right-2 top-1/2 -translate-y-1/2 rounded p-1 text-ink-400 transition hover:bg-subtle hover:text-ink-600 focus:outline-none focus:ring-2 focus:ring-brand-500/30"
        aria-label={show ? '点击可显示' : '点击可隐藏'}
        title={show ? '点击可显示' : '点击可隐藏'}
      >
        {show ? <EyeIcon size={16} /> : <EyeOffIcon size={16} />}
      </button>
    </div>
  );
}

/** 模型设置表单，字段与原实现一一对应。 */
export function ProviderForm({
  value,
  secretResetKey,
  onChange,
  onSelectProvider,
  onSubmit,
  submitting = false,
  onRevealSecret,
}: ProviderFormProps) {
  return (
    <div className="flex flex-col gap-4">
      <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
        <Field label="提供商">
          <Select
            value={value.providerKey ?? 'custom'}
            onChange={(event) => onSelectProvider(event.target.value)}
          >
            {PROVIDER_PRESETS.map((item) => (
              <option key={item.key} value={item.key}>
                {item.label}
              </option>
            ))}
          </Select>
        </Field>

        <Field label="模型名称">
          <Input
            value={value.model}
            onChange={(event) => {
              const next = event.target.value;
              // 模型名称同时作为后端唯一键 name
              onChange({ model: next, name: next });
            }}
            placeholder="如 gpt-4o-mini / deepseek-chat"
          />
        </Field>
      </div>

      <Field label="接口地址" hint="OpenAI 兼容协议的 API 地址，通常以 /v1 结尾">
        <Input
          value={value.baseUrl}
          onChange={(event) => onChange({ baseUrl: event.target.value })}
          placeholder="https://api.openai.com/v1"
        />
      </Field>

      <Field
        label={
          <span className="flex items-center gap-2">
            <span>访问密钥</span>
            {value.apiKeyConfigured && !value.apiKey ? (
              <span className="inline-flex items-center rounded bg-success-soft px-1.5 py-0.5 text-xs text-success">
                已设置
              </span>
            ) : null}
          </span>
        }
        hint={
          value.apiKeyConfigured
            ? '当前已保存密钥，修改时输入新值即可替换；留空保持原值'
            : '留空表示保持原值不变（新增模型时必须填写）'
        }
      >
        <SecretApiKeyInput
          key={secretResetKey}
          value={value.apiKey}
          onChange={(next) => onChange({ apiKey: next })}
          configured={value.apiKeyConfigured ?? false}
          resetKey={secretResetKey}
          onReveal={onRevealSecret}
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
