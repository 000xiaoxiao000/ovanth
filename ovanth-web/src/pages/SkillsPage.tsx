import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import type { BindingItem, CapabilitySummary, CapabilityVersionSummary, SkillResolveResponse } from '@/api';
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
  deleteCapability,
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
  flowConfig: '',
  enabled: true,
  defaultSkill: true,
};

const DEFAULT_BINDING_FORM: BindingFormValue = {
  applicationId: 'default',
  intent: '',
  skillKey: 'summary',
  bindConfig: '',
  enabled: true,
  priority: 100,
};

const DEFAULT_RESOLVE_FORM: SkillResolveForm = {
  applicationId: 'default',
  intent: '',
  skillKey: '',
  skillVersion: '',
};

/** 删除/归档确认目标：能力级删除 或 版本级归档 */
type PendingDelete =
  | { kind: 'capability'; item: CapabilitySummary }
  | { kind: 'version'; item: CapabilityVersionSummary; skillKey: string }
  | null;

/**
 * 能力中心（重构后）：能力主档列表 / 版本历史 / 能力匹配 / 新增编辑能力 / 接入业务 / 当前接入。
 * - 能力级操作：启停 / 删除；
 * - 版本级操作：编辑 / 发布（设为当前）/ 归档。
 */
export function SkillsPage() {
  const { ctx } = useConsole();
  const { notify } = useToast();
  const { register } = usePageRefresh();
  const { loading, run } = useAsyncAction();
  const [searchParams] = useSearchParams();

  const initialSkillKey = searchParams.get('skillKey') || '';

  const [skills, setSkills] = useState<CapabilitySummary[]>([]);
  const [skillVersions, setSkillVersions] = useState<CapabilityVersionSummary[]>([]);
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
  const [pendingDelete, setPendingDelete] = useState<PendingDelete>(null);

  const skillFormRef = useRef<HTMLDivElement | null>(null);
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

  /** 版本列表成功后反向回填能力表单（取 current 或首项） */
  const refreshSkillVersions = useCallback(
    async (skillKey: string): Promise<CapabilityVersionSummary[]> => {
      if (!skillKey) return [];
      const data = await run(
        async () => {
          const versions = await listSkillVersions(ctx, skillKey);
          setSkillVersions(versions);
          const current = versions.find((item) => item.current) || versions[0];
          if (current) {
            setSkillForm((prev) => ({
              ...prev,
              skillKey,
              skillName: prev.skillName || skillKey,
              skillType: prev.skillType,
              version: current.version,
              description: prev.description || '',
              instruction: current.instruction || '',
              toolPolicy: current.toolPolicy || '',
              flowConfig: current.flowConfig || '',
              enabled: prev.enabled,
              defaultSkill: Boolean(current.current),
            }));
            setSelectedSkillKey(skillKey);
            selectedSkillKeyRef.current = skillKey;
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

  /** 首次加载且未选中时，自动选中首个能力并联动版本 / 绑定 */
  const refreshSkills = useCallback(async (): Promise<CapabilitySummary[]> => {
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

  /** 刷新能力 + 绑定 + 当前选中的版本 */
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

  useEffect(() => {
    void refreshBindings(bindingForm.applicationId);
  }, [bindingForm.applicationId, refreshBindings]);

  const skillChoiceOptions = useMemo<Option[]>(() => {
    const presetKeys = new Set(SKILL_PRESETS.map((item) => item.value));
    return [
      ...SKILL_PRESETS.map((item) => ({ value: item.value, label: item.label })),
      ...skills
        .filter((item) => !presetKeys.has(item.skillKey))
        .map((item) => ({ value: item.skillKey, label: item.skillName })),
    ];
  }, [skills]);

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

  const handleEditVersion = useCallback(
    (item: CapabilityVersionSummary) => {
      const skillKey = selectedSkillKeyRef.current || skillForm.skillKey;
      setSkillForm((prev) => ({
        ...prev,
        skillKey,
        version: item.version,
        instruction: item.instruction || '',
        toolPolicy: item.toolPolicy || '',
        flowConfig: item.flowConfig || '',
        defaultSkill: Boolean(item.current),
      }));
      setEditingSkillVersion(`${skillKey}@${item.version}`);
      notify(`正在编辑 ${skillKey}@${item.version}`, 'ok');
      requestAnimationFrame(() => {
        skillFormRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' });
      });
    },
    [notify, skillForm.skillKey],
  );

  const handleToggleEnabled = useCallback(
    async (item: CapabilitySummary, enabled: boolean) => {
      await run(async () => {
        await setSkillEnabled(ctx, item.skillKey, '', enabled);
        notify(enabled ? '能力已启用' : '能力已停用', 'ok');
        await refreshSkills();
        if (selectedSkillKeyRef.current) {
          await refreshSkillVersions(selectedSkillKeyRef.current);
        }
        await refreshBindings(bindingAppIdRef.current);
      });
    },
    [ctx, notify, refreshBindings, refreshSkillVersions, refreshSkills, run],
  );

  const handlePublish = useCallback(
    async (skillKey: string, version: string) => {
      await run(async () => {
        await publishSkill(ctx, skillKey, version);
        notify('版本已设为当前', 'ok');
        await refreshSkills();
        await refreshSkillVersions(skillKey);
      });
    },
    [ctx, notify, refreshSkillVersions, refreshSkills, run],
  );

  const handleConfirmDelete = useCallback(async () => {
    const target = pendingDelete;
    if (!target) return;
    setPendingDelete(null);
    await run(async () => {
      if (target.kind === 'capability') {
        await deleteCapability(ctx, target.item.skillKey);
        notify('能力已删除', 'ok');
        setEditingSkillVersion('');
        setSelectedSkillKey((prev) => (prev === target.item.skillKey ? '' : prev));
        if (selectedSkillKeyRef.current === target.item.skillKey) {
          selectedSkillKeyRef.current = '';
        }
        await refreshSkills();
        if (selectedSkillKeyRef.current) {
          await refreshSkillVersions(selectedSkillKeyRef.current);
        }
      } else {
        await deleteSkillVersion(ctx, target.skillKey, target.item.version);
        notify('版本已归档', 'ok');
        setEditingSkillVersion((prev) =>
          prev === `${target.skillKey}@${target.item.version}` ? '' : prev,
        );
        await refreshSkills();
        await refreshSkillVersions(target.skillKey);
      }
      await refreshBindings(bindingAppIdRef.current);
    });
  }, [ctx, notify, pendingDelete, refreshBindings, refreshSkillVersions, refreshSkills, run]);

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

  const view = useListView<CapabilitySummary>('skills', skills, (item) => [
    item.skillKey,
    item.skillName,
    item.skillType,
    item.currentVersion,
    item.description,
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
              placeholder="搜索编号、名称、用途、当前版本"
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
              onDelete={(item) => setPendingDelete({ kind: 'capability', item })}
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
              skillKey={selectedSkillKey}
              editingKey={editingSkillVersion}
              onEdit={handleEditVersion}
              onPublish={(skillKey, version) => void handlePublish(skillKey, version)}
              onArchive={(item) =>
                setPendingDelete({ kind: 'version', item, skillKey: selectedSkillKey })
              }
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
        title={
          pendingDelete?.kind === 'capability'
            ? `确定删除能力 ${pendingDelete.item.skillKey} 吗？`
            : `确定归档版本 ${pendingDelete?.item.version ?? ''} 吗？`
        }
        description={
          pendingDelete?.kind === 'capability'
            ? '删除能力会同时删除其全部版本（保留业务绑定便于排查）。'
            : '归档后该版本不再可被解析命中。'
        }
        confirmText={pendingDelete?.kind === 'capability' ? '删除' : '归档'}
        onConfirm={() => void handleConfirmDelete()}
        onCancel={() => setPendingDelete(null)}
      />
    </>
  );
}
