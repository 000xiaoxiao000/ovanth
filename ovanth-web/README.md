# ovanth-web

`ovanth-web` 是 Ovanth 平台的**前端管理控制台**，基于 React 18 + TypeScript + Vite 5 + Tailwind CSS + react-router 6 构建。它连接 `ovanth-service`（默认 `8898`），提供任务监控、技能/能力管理、Provider 配置、应用与准入、文件与资产、平台配置等可视化操作界面。控制台界面设计遵循平台「业务零 AI 代码、平台负责编排」的边界——这里只做配置与观测，不写任何领域 Prompt。

## 技术栈

| 技术 | 用途 |
| --- | --- |
| React 18.3 | UI 框架 |
| TypeScript 5.7 | 类型系统 |
| Vite 5 | 开发服务器与构建 |
| Tailwind CSS 3.4 | 样式 |
| react-router-dom 6 | 路由（每个原 tab 升级为独立路由，保留 `?taskId` / `?skillKey` 等深链） |

## 目录结构

```text
ovanth-web/
├── index.html
├── package.json
├── vite.config.ts          # 代理 /api、/actuator → http://localhost:8898
├── tailwind.config.js
├── tsconfig.json
└── src/
    ├── api.ts              # fetch 封装 + 类型定义 (X-Console-Token / X-Tenant-Id)
    ├── App.tsx / main.tsx / router.tsx
    ├── layout/            # AppLayout / Sidebar / Header / SettingsDialog
    ├── pages/            # 九个路由页面
    ├── services/         # application / file / platform / skill / task 服务封装
    ├── components/       # ui / business（表格、表单、状态徽章等）
    ├── hooks/ / context/ / constants/
    └── lib/
```

## 页面与路由

```mermaid
graph LR
  Root["/"] --> Tasks["/tasks 任务"]
  Root --> Session["/session 会话"]
  Root --> Skills["/skills 技能/能力"]
  Root --> Files["/files 文件/资产"]
  Root --> Providers["/providers Provider"]
  Root --> Apps["/applications 应用"]
  Root --> Config["/config 平台配置"]
  Root --> Overview["/overview 概览"]
```

| 路由 | 页面 | 功能 |
| --- | --- | --- |
| `/tasks` | TasksPage | AI 任务列表、状态筛选、详情抽屉、批量确认 |
| `/session` | SessionPage | 按会话聚合的任务时间线 |
| `/skills` | SkillsPage | 能力（Capability/Skill）主档、版本、发布、绑定、文件导入预览 |
| `/files` | FilesPage | 资产文件上传、预览、下载、元数据管理 |
| `/providers` | ProvidersPage | 租户级 Provider 增删改、密钥保存后回显 |
| `/applications` | ApplicationsPage | 业务应用注册、令牌轮换/吊销、准入与配额概览 |
| `/config` | ConfigPage | 模型、工具网关、连接器发现状态总览 |
| `/overview` | OverviewPage | 平台运行概览 |

## 与后端的交互

- 请求封装位于 `src/api.ts`：统一附加 `X-Console-Token`、`X-Tenant-Id`，多部分表单自动去除 `Content-Type` 以走 `multipart/form-data`。
- 业务类型集中在 `api.ts`（`TaskItem` / `SkillItem` / `CapabilitySummary` / `ProviderItem` / `FileItem` / `ConfigResponse` 等）。
- 业务服务封装在 `src/services/`（`taskService` / `skillService` / `applicationService` / `fileService` / `platformService`）。

## 运行

```bash
cd ovanth-web
npm install
npm run dev
```

开发地址：`http://localhost:5173`。`vite.config.ts` 默认将 `/api` 与 `/actuator` 代理到 `http://localhost:8898`。

> 若已设置 `OVANTH_CONSOLE_TOKEN`，控制台请求需携带相同的 `X-Console-Token`；未设置时后端不校验，便于本地开发。

## 构建与预览

```bash
npm run build      # 产物输出到 dist/
npm run preview    # 本地预览 dist/
```

生产部署建议将 `dist/` 交由 Nginx / 网关托管，并将 `/api`、`/actuator` 转发到 `ovanth-service`。
