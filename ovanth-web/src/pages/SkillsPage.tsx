import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import type { BindingItem, SkillItem, SkillResolveResponse } from '@/api';
import { Card } from '@/components/ui/Card';
import { ConfirmDialog } from '@/components/ui/ConfirmDialog';
import { SearchBar } from '@/components/ui/SearchBar';
import { BindingForm } from '@/components/business/BindingForm';
import { BindingTable } from '@/components/business/BindingTable';
import { SkillForm } from '@/components/business/SkillForm';
import { SkillResolvePanel } from '@/components/business/SkillResolvePanel';
import { SkillTable } from '@/components/business/SkillTable';
import { SkillVersionTable } from '@/components/business/SkillVersionTable';
import { PAGE_SIZE_OPTIONS, SKILL_PRESETS, type Option } from '@/constants/options';
import { useConsole } from '@/context/ConsoleContext';
import { usePageRefresh } from '@/context/PageRefreshContext';
import { useToast } from '@/context/ToastContext';
import { useAsyncAction } from '@/hooks/useAsyncAction';
import { useListView } from '@/hooks/useListView';
import {
  deleteSkillVersion,
  listBindings,
  listSkills,
  listSkillVersions,
  publishSkill,
  resolveSkill,
  saveBinding,
  saveSkill,
  setSkillEnabled,
  type BindingFormValue,
  type SkillFormValue,
  type SkillResolveForm,
} from '@/services/skillService';

const DEFAULT_SKILL_FORM: SkillFormValue = {
  skillKey: 'summary',
  skillName: '内容总结',
  skillType: 'PROMPT',
  version: 'v1',
  description: '把长内容整理成简明摘要',
  instruction: '请把用户输入整理成简短、清晰的中文摘要，不要使用难懂术语。',
  toolPolicy: '',
  enabled: true,
  defaultSkill: true,
};

const DEFAULT_BINDING_FORM: BindingFormValue = {
  applicationId: 'default',
  intent: '',
  skillKey: 'summary',
  bindConfig: '',
  enabled: true,
  defaultBinding: true,
};

const DEFAULT_RESOLVE_FORM: SkillResolveForm = {
  applicationId: 'default',
  intent: '',
  skillKey: '',
  skillVersion: '',
};

/**
 * 能力中心：能力列表 / 版本历史 / 能力匹配 / 新增编辑能力 / 接入业务 / 当前接入。
 *
 * 对齐原实现的高风险点：
 * 1. `refreshSkillVersions` 成功后反向回填 `skillForm`（取 current 或首项）；空结果时清理选中与编辑态；
 * 2. `deleteSkillVersion` 的三级 fallback；
 * 3. `saveSkill` body 附 `publishedAt: null`（见 skillService）；
 * 4. `skillChoiceOptions` = SKILL_PRESETS + 后端 skills 去重合并；
 * 5. 「编辑」后 requestAnimationFrame + scrollIntoView 定位到表单。
 */
export function SkillsPage() {
  const { ctx } = useConsole();
  const { notify } = useToast();
  const { register } = usePageRefresh();
  const { loading, run } = useAsyncAction();
  const [searchParams] = useSearchParams();

  /** 支持 ?skillKey=xxx 深链：作为初始选中，阻止列表自动选中首项 */
  const initialSkillKey = searchParams.get('skillKey') || '';

  const [skills, setSkills] = useState<SkillItem[]>([]);
  const [skillVersions, setSkillVersions] = useState<SkillItem[]>([]);
  const [bindings, setBindings] = useState<BindingItem[]>([]);
  const [selectedSkillKey, setSelectedSkillKey] = useState<string>(initialSkillKey);
  const [editingSkillVersion, setEditingSkillVersion] = useState<string>('');
  const [skillForm, setSkillForm] = useState<SkillFormValue>(() =>
    initialSkillKey
      ? { ...DEFAULT_SKILL_FORM, skillKey: initialSkillKey }
      : { ...DEFAULT_SKILL_FORM },
  );
  const [bindingForm, setBindingForm] = useState<BindingFormValue>({ ...DEFAULT_BINDING_FORM });
  const [resolveForm, setResolveForm] = useState<SkillResolveForm>({ ...DEFAULT_RESOLVE_FORM });
  const [resolveResult, setResolveResult] = useState<SkillResolveResponse | null>(null);
  const [pendingDelete, setPendingDelete] = useState<SkillItem | null>(null);

  const skillFormRef = useRef<HTMLDivElement | null>(null);
  /** ref 镜像，保证 refresh 系列回调引用稳定（避免 useEffect 死循环） */
  const selectedSkillKeyRef = useRef<string>(initialSkillKey);
  const bindingAppIdRef = useRef<string>(DEFAULT_BINDING_FORM.applicationId);

  useEffect(() => {
    selectedSkillKeyRef.current = selectedSkillKey;
  }, [selectedSkillKey]);

  useEffect(() => {
    bindingAppIdRef.current = bindingForm.applicationId;
  }, [bindingForm.applicationId]);

  const refreshBindings = useCallback(
    async (applicationId: string) => {
      if (!applicationId) return;
      await run(
        async () => {
          const data = await listBindings(ctx, applicationId);
          setBindings(data);
        },
        { onError: () => setBindings([]) },
      );
    },
    [ctx, run],
  );

  /** 高风险点 1：版本列表成功后反向回填能力表单 */
  const refreshSkillVersions = useCallback(
    async (skillKey: string): Promise<SkillItem[]> => {
      if (!skillKey) return [];
      const data = await run(
        async () => {
          const versions = await listSkillVersions(ctx, skillKey);
          setSkillVersions(versions);
          const current = versions.find((item) => item.current) || versions[0];
          if (current) {
            setSkillForm((prev) => ({
              ...prev,
              skillKey: current.skillKey,
              skillName: current.skillName,
              skillType: current.skillType,
              version: current.version,
              description: current.description || '',
              instruction: current.instruction || '',
              toolPolicy: current.toolPolicy || '',
              enabled: current.enabled,
              defaultSkill: Boolean(current.current),
            }));
            setSelectedSkillKey(current.skillKey);
            selectedSkillKeyRef.current = current.skillKey;
          } else {
            setSelectedSkillKey((prev) => (prev === skillKey ? '' : prev));
            if (selectedSkillKeyRef.current === skillKey) {
              selectedSkillKeyRef.current = '';
            }
            setEditingSkillVersion((prev) => (prev.startsWith(`${skillKey}@`) ? '' : prev));
          }
          return versions;
        },
        { onError: () => setSkillVersions([]) },
      );
      return data ?? [];
    },
    [ctx, run],
  );

  /** 与原 refreshSkills 一致：首次加载且未选中时，自动选中首个能力并联动版本 / 绑定 */
  const refreshSkills = useCallback(async (): Promise<SkillItem[]> => {
    const data = await run(
      async () => {
        const list = await listSkills(ctx);
        setSkills(list);
        if (list.length && !selectedSkillKeyRef.current) {
          const first = list[0];
          selectedSkillKeyRef.current = first.skillKey;
          setSelectedSkillKey(first.skillKey);
          setSkillForm((prev) => ({ ...prev, skillKey: first.skillKey }));
          await refreshSkillVersions(first.skillKey);
          await refreshBindings(bindingAppIdRef.current);
        }
        return list;
      },
      { onError: () => setSkills([]) },
    );
    return data ?? [];
  }, [ctx, refreshBindings, refreshSkillVersions, run]);

  /** 等价原 reloadCurrentTab('skills')：刷新能力 + 绑定 + 当前选中的版本 */
  const reload = useCallback(async () => {
    await refreshSkills();
    await refreshBindings(bindingAppIdRef.current);
    if (selectedSkillKeyRef.current) {
      await refreshSkillVersions(selectedSkillKeyRef.current);
    }
  }, [refreshBindings, refreshSkillVersions, refreshSkills]);

  useEffect(() => {
    void reload();
  }, [reload]);

  useEffect(() => register(() => reload()), [register, reload]);

  /** 切换「接入业务」的业务后，当前接入表跟随刷新（原实现需触发一次保存才会更新） */
  useEffect(() => {
    void refreshBindings(bindingForm.applicationId);
  }, [bindingForm.applicationId, refreshBindings]);

  /** 高风险点 4：预设 + 后端能力去重合并 */
  const skillChoiceOptions = useMemo<Option[]>(() => {
    const presetKeys = new Set(SKILL_PRESETS.map((item) => item.value));
    return [
      ...SKILL_PRESETS.map((item) => ({ value: item.value, label: item.label })),
      ...skills
        .filter((item) => !presetKeys.has(item.skillKey))
        .map((item) => ({ value: item.skillKey, label: item.skillName })),
    ];
  }, [skills]);

  /** 等价原 applySkillPreset：命中预设才覆盖名称 / 说明 / 处理要求 */
  const applySkillPreset = useCallback((skillKey: string) => {
    const preset = SKILL_PRESETS.find((item) => item.value === skillKey);
    setSkillForm((prev) => ({
      ...prev,
      skillKey,
      skillName: preset?.name || prev.skillName,
      skillType: 'PROMPT',
      description: preset?.description || prev.description,
      instruction: preset?.instruction || prev.instruction,
    }));
  }, []);

  /** 等价原 loadSkillByKey */
  const handleOpenVersions = useCallback(
    async (skillKey: string) => {
      setSelectedSkillKey(skillKey);
      selectedSkillKeyRef.current = skillKey;
      setSkillForm((prev) => ({ ...prev, skillKey }));
      setEditingSkillVersion('');
      await refreshSkillVersions(skillKey);
    },
    [refreshSkillVersions],
  );

  /** 等价原 editSkillVersion：回填表单 + 高亮 + 提示 + 滚动定位 */
  const handleEditVersion = useCallback(
    (item: SkillItem) => {
      setSkillForm((prev) => ({
        ...prev,
        skillKey: item.skillKey,
        version: item.version,
        skillName: item.skillName,
        skillType: item.skillType,
        description: item.description || '',
        instruction: item.instruction || '',
        toolPolicy: item.toolPolicy || '',
        enabled: item.enabled,
        defaultSkill: Boolean(item.current),
      }));
      setSelectedSkillKey(item.skillKey);
      selectedSkillKeyRef.current = item.skillKey;
      setEditingSkillVersion(`${item.skillKey}@${item.version}`);
      notify(`正在编辑 ${item.skillKey}@${item.version}`, 'ok');
      requestAnimationFrame(() => {
        skillFormRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' });
      });
    },
    [notify],
  );

  const handleToggleEnabled = useCallback(
    async (item: SkillItem, enabled: boolean) => {
      await run(async () => {
        await setSkillEnabled(ctx, item.skillKey, item.version, enabled);
        notify(enabled ? '能力已启用' : '能力已停用', 'ok');
        await refreshSkills();
        await refreshSkillVersions(item.skillKey);
        await refreshBindings(bindingAppIdRef.current);
      });
    },
    [ctx, notify, refreshBindings, refreshSkillVersions, refreshSkills, run],
  );

  const handlePublish = useCallback(
    async (skillKey: string, version: string) => {
      await run(async () => {
        await publishSkill(ctx, skillKey, version);
        notify('版本已切换', 'ok');
        await refreshSkills();
        await refreshSkillVersions(skillKey);
      });
    },
    [ctx, notify, refreshSkillVersions, refreshSkills, run],
  );

  /** 高风险点 2：删除版本后的三级 fallback */
  const handleConfirmDelete = useCallback(async () => {
    const target = pendingDelete;
    if (!target) return;
    setPendingDelete(null);
    await run(async () => {
      await deleteSkillVersion(ctx, target.skillKey, target.version);
      notify('能力版本已删除', 'ok');
      setEditingSkillVersion((prev) =>
        prev === `${target.skillKey}@${target.version}` ? '' : prev,
      );
      const remaining = await refreshSkills();
      if (remaining.some((item) => item.skillKey === target.skillKey)) {
        // ① 该能力还有其他版本 → 刷新它的版本列表
        await refreshSkillVersions(target.skillKey);
      } else {
        const first = remaining[0];
        if (first) {
          // ② 该能力已整体删除 → 回落到第一个能力
          await refreshSkillVersions(first.skillKey);
        } else {
          // ③ 一个能力都没有了 → 清空版本列表并回到默认预设
          setSkillVersions([]);
          applySkillPreset(SKILL_PRESETS[0].value);
          setSelectedSkillKey('');
          selectedSkillKeyRef.current = '';
        }
      }
      await refreshBindings(bindingAppIdRef.current);
    });
  }, [
    applySkillPreset,
    ctx,
    notify,
    pendingDelete,
    refreshBindings,
    refreshSkillVersions,
    refreshSkills,
    run,
  ]);

  const handleSaveSkill = useCallback(async () => {
    await run(async () => {
      await saveSkill(ctx, skillForm);
      notify('能力已保存', 'ok');
      await refreshSkills();
      await refreshSkillVersions(skillForm.skillKey);
    });
  }, [ctx, notify, refreshSkillVersions, refreshSkills, run, skillForm]);

  const handleSaveBinding = useCallback(async () => {
    await run(async () => {
      await saveBinding(ctx, bindingForm);
      notify('绑定已保存', 'ok');
      await refreshBindings(bindingForm.applicationId);
    });
  }, [bindingForm, ctx, notify, refreshBindings, run]);

  const handleResolve = useCallback(async () => {
    await run(async () => {
      const data = await resolveSkill(ctx, resolveForm);
      setResolveResult(data);
    });
  }, [ctx, resolveForm, run]);

  const view = useListView<SkillItem>('skills', skills, (item) => [
    item.skillKey,
    item.skillName,
    item.skillType,
    item.version,
    item.description,
    item.instruction,
    item.toolPolicy,
  ]);

  return (
    <>
      <div className="grid grid-cols-1 gap-4 xl:grid-cols-[minmax(0,1fr)_minmax(0,520px)]">
        <div className="flex min-w-0 flex-col gap-4">
          <Card title="能力列表">
            <SearchBar
              className="mb-3"
              value={view.state.search}
              onChange={(value) => view.setState({ search: value, page: 1 })}
              placeholder="搜索编号、名称、用途、版本"
              pageSize={view.state.pageSize}
              onPageSizeChange={(size) => view.setState({ pageSize: size, page: 1 })}
              pageSizeOptions={PAGE_SIZE_OPTIONS}
              total={view.total}
              start={view.start}
              end={view.end}
              currentPage={view.currentPage}
              pageCount={view.pageCount}
              onPageChange={(page) => view.setState({ page })}
            />
            <SkillTable
              rows={view.items}
              loading={loading && !skills.length}
              onOpenVersions={(skillKey) => void handleOpenVersions(skillKey)}
              onToggleEnabled={(item, enabled) => void handleToggleEnabled(item, enabled)}
              onPublish={(skillKey, version) => void handlePublish(skillKey, version)}
              onDelete={(item) => setPendingDelete(item)}
            />
          </Card>

          <Card
            title="版本历史"
            extra={
              selectedSkillKey ? (
                <code className="font-mono text-sm text-ink-500">{selectedSkillKey}</code>
              ) : null
            }
          >
            <SkillVersionTable
              rows={skillVersions}
              editingKey={editingSkillVersion}
              onEdit={handleEditVersion}
              onToggleEnabled={(item, enabled) => void handleToggleEnabled(item, enabled)}
              onPublish={(skillKey, version) => void handlePublish(skillKey, version)}
              onDelete={(item) => setPendingDelete(item)}
            />
          </Card>

          <Card title="能力匹配">
            <SkillResolvePanel
              form={resolveForm}
              onChange={(patch) => setResolveForm((prev) => ({ ...prev, ...patch }))}
              onResolve={() => void handleResolve()}
              result={resolveResult}
              skillOptions={skillChoiceOptions}
              loading={loading}
            />
          </Card>
        </div>

        <div className="flex min-w-0 flex-col gap-4 xl:self-start">
          <Card title={editingSkillVersion ? `编辑能力 ${editingSkillVersion}` : '新增或更新能力'}>
            <SkillForm
              ref={skillFormRef}
              value={skillForm}
              onChange={(patch) => setSkillForm((prev) => ({ ...prev, ...patch }))}
              onPresetChange={applySkillPreset}
              onSubmit={() => void handleSaveSkill()}
              skillOptions={skillChoiceOptions}
              submitting={loading}
            />
          </Card>

          <Card title="接入业务">
            <BindingForm
              value={bindingForm}
              onChange={(patch) => setBindingForm((prev) => ({ ...prev, ...patch }))}
              onSubmit={() => void handleSaveBinding()}
              skillOptions={skillChoiceOptions}
              submitting={loading}
            />
          </Card>

          <Card title="当前接入">
            <BindingTable rows={bindings} />
          </Card>
        </div>
      </div>

      <ConfirmDialog
        open={Boolean(pendingDelete)}
        title={`确定删除 ${pendingDelete?.skillKey ?? ''}@${pendingDelete?.version ?? ''} 吗？`}
        description="删除最后一个版本会同时清理相关业务绑定。"
        confirmText="删除"
        onConfirm={() => void handleConfirmDelete()}
        onCancel={() => setPendingDelete(null)}
      />
    </>
  );
}
