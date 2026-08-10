import {
  apiFetch,
  apiFetchBlob,
  type FileItem,
  type FileSkillImportItem,
  type FileSkillPreviewResponse,
} from '@/api';
import type { RequestCtx } from '@/services/types';

export type FileFormValue = {
  displayName: string;
  description: string;
  tags: string;
  enabled: boolean;
};

export type SkillImportResult = { imported: number };

/**
 * 文件列表。
 * ⚠️ 原实现只传 token（**不带 X-Tenant-Id 头**）。
 */
export async function listFiles(ctx: RequestCtx): Promise<FileItem[]> {
  return apiFetch<FileItem[]>(
    ctx.apiBase,
    `/console/files?tenantId=${encodeURIComponent(ctx.tenantId)}`,
    { token: ctx.token },
  );
}

/**
 * 上传文件（多文件）。
 * ⚠️ FormData 必须 append 空的 description / tags（原 App.tsx L829-L830）。
 */
export async function uploadFiles(
  ctx: RequestCtx,
  inputFiles: FileList | File[],
): Promise<FileItem[]> {
  const list = Array.from(inputFiles);
  const formData = new FormData();
  list.forEach((file) => formData.append('files', file));
  formData.append('description', '');
  formData.append('tags', '');
  return apiFetch<FileItem[]>(
    ctx.apiBase,
    `/console/files?tenantId=${encodeURIComponent(ctx.tenantId)}`,
    {
      method: 'POST',
      token: ctx.token,
      tenantId: ctx.tenantId,
      body: formData,
    },
  );
}

/** 更新文件信息。带 token + tenantId 头。 */
export async function updateFile(
  ctx: RequestCtx,
  fileId: string,
  form: FileFormValue,
): Promise<void> {
  await apiFetch<void>(
    ctx.apiBase,
    `/console/files/${encodeURIComponent(fileId)}?tenantId=${encodeURIComponent(ctx.tenantId)}`,
    {
      method: 'PUT',
      token: ctx.token,
      tenantId: ctx.tenantId,
      body: JSON.stringify(form),
    },
  );
}

/** 删除文件。带 token + tenantId 头。 */
export async function deleteFile(ctx: RequestCtx, fileId: string): Promise<void> {
  await apiFetch<void>(
    ctx.apiBase,
    `/console/files/${encodeURIComponent(fileId)}?tenantId=${encodeURIComponent(ctx.tenantId)}`,
    {
      method: 'DELETE',
      token: ctx.token,
      tenantId: ctx.tenantId,
    },
  );
}

/**
 * 下载文件：blob → objectURL → 隐藏 <a> 点击 → revoke（原 App.tsx L874-L891 全流程照抄）。
 */
export async function downloadFile(ctx: RequestCtx, file: FileItem): Promise<void> {
  const blob = await apiFetchBlob(
    ctx.apiBase,
    `/console/files/${encodeURIComponent(file.fileId)}/download?tenantId=${encodeURIComponent(ctx.tenantId)}`,
    {
      token: ctx.token,
      tenantId: ctx.tenantId,
    },
  );
  const url = window.URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = file.displayName || file.originalName || 'file';
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.URL.revokeObjectURL(url);
}

/** 解析文件中的能力候选。带 token + tenantId 头。 */
export async function previewSkillImport(
  ctx: RequestCtx,
  fileId: string,
): Promise<FileSkillPreviewResponse> {
  return apiFetch<FileSkillPreviewResponse>(
    ctx.apiBase,
    `/console/files/${encodeURIComponent(fileId)}/skill-preview?tenantId=${encodeURIComponent(ctx.tenantId)}`,
    { token: ctx.token, tenantId: ctx.tenantId },
  );
}

/** 导入选中的能力候选。带 token + tenantId 头。 */
export async function importSkills(
  ctx: RequestCtx,
  fileId: string,
  items: FileSkillImportItem[],
): Promise<SkillImportResult> {
  return apiFetch<SkillImportResult>(
    ctx.apiBase,
    `/console/files/${encodeURIComponent(fileId)}/skill-import?tenantId=${encodeURIComponent(ctx.tenantId)}`,
    {
      method: 'POST',
      token: ctx.token,
      tenantId: ctx.tenantId,
      body: JSON.stringify({ items }),
    },
  );
}
