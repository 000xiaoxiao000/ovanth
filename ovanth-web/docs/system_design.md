# ovanth-web 换肤重构 · 系统设计与任务拆解

> 版本：v1.0　作者：架构师（高见远）
> 目标：把 `ovanth-web` 从「深色单文件巨石控制台」重构为「现代浅色 SaaS 风格、路由化、组件化」的控制台前端。
> **硬约束：功能零删减、后端 API 零改动、技术栈保留（React 18 + TS + Vite 5）。**

---

## Part A · 系统设计

### 1. 实现方案概述（Implementation Approach）

#### 1.1 现状分析（基于真实代码）

| 项 | 现状 |
|---|---|
| 入口 | `src/main.tsx` → `<App />`，引入 `src/styles.css` |
| 主体 | `src/App.tsx` **1668 行单文件**，一个 `App()` 函数内含 6 个模块全部 UI |
| 状态 | 30+ 个 `useState` 全部平铺在 `App()` 中；`tab` 状态切换视图（非路由） |
| 数据层 | `src/api.ts` 已封装 `apiFetch` / `apiFetchBlob` / `apiFetchText` + 全量 TS 类型，**质量良好，直接复用，一行不改** |
| 样式 | `src/styles.css` 431 行，深色主题（`--bg:#0a1220` / `--accent:#4dd6c0`），全局 class 选择器 |
| 依赖 | 仅 `react` / `react-dom`（无路由、无 UI 库、无 CSS 框架） |
| 代理 | `vite.config.ts` 已配 `/api` 与 `/actuator` → `http://localhost:8898` |

#### 1.2 核心技术难点

1. **巨石拆分的等价性风险**——1668 行里散落着大量隐式联动（如 `refreshSkillVersions` 会反向回填 `skillForm`、`deleteSkillVersion` 后的级联 fallback、`refreshTasks` 首次自动加载第一条详情）。拆分必须**逐条搬运**，不能"重写逻辑"。
2. **跨页共享状态**——`apiBase` / `token` / `tenantId` / `health` / `toast` 是全局的；`listView`（search/page/pageSize）在原实现中**切 tab 不丢失**。路由化后必须用 Context 保持等价体验。
3. **深色 → 浅色的语义重建**——原 CSS 用 `.badge.b-DONE` 这类全局 class，Tailwind 化后要把「状态语义」收敛成 `StatusTag` 组件的 tone 映射表，而不是散落的 class 字符串。
4. **无 UI 库约束下的交互控件**——Modal / Drawer / ConfirmDialog / Toast 需自研（原代码用了 `window.confirm`，浅色 SaaS 风必须替换为自绘弹窗）。

#### 1.3 技术选型

| 类别 | 选型 | 理由 |
|---|---|---|
| 框架 | **保留** React 18.3 + TypeScript 5.7 + Vite 5.4 | 硬约束 |
| 样式 | **新增** Tailwind CSS 3.4 + PostCSS + Autoprefixer（devDependency） | 唯一允许的新增样式工具；原子化 + 设计令牌集中在 `tailwind.config.js`，换肤一处生效 |
| 路由 | **新增** react-router-dom 6.26（`createBrowserRouter` + `RouterProvider`） | 用真实 URL 替代 `tab` 状态；支持刷新保持、深链、面包屑 |
| 状态 | React Context + Hooks（**不引 redux/zustand**） | 状态规模小（3 类全局状态），Context 足够；减少心智负担 |
| 图标 | 内联 SVG（`src/components/ui/icons.tsx`，约 16 个） | 不引 lucide/antd-icons，零依赖，体积可控 |
| 组件库 | **禁止** antd / MUI | 硬约束；自研 20 个轻量 UI 原语 |
| 数据层 | 复用 `src/api.ts` | 类型契约与 fetch 封装已完备 |

**架构模式**：分层 + 容器/展示分离
```
pages（容器：数据编排 + 状态）
  └── components/business（业务展示组件：接收 props，无 fetch）
        └── components/ui（无业务的 UI 原语）
services（API 调用，纯函数，输入 RequestCtx）
  └── api.ts（不动）
context/hooks（跨页状态）
lib/constants（纯函数与常量）
```

#### 1.4 与现有代码的衔接方式

- `src/api.ts`：**零改动**，`services/*` 在其之上薄封装（拼 query、拼 body），页面不直接调 `apiFetch`。
- **所有 REST 路径原样保留**（见 §附录 A 接口清单），仅从 `App.tsx` 平移到 `services/*`。
- `src/styles.css`：**删除**，由 `src/index.css`（Tailwind 三指令 + 极少量 base/scrollbar/滚动条样式）取代。
- `vite.config.ts`：仅**追加** `resolve.alias`（`@` → `src`），proxy 段落**不动**。
- `index.html`：仅在 `<body>` 上加 `class="bg-canvas text-primary antialiased"`，其余不动。
- `localStorage` key（`ovanth-api-base` / `ovanth-console-token` / `ovanth-tenant-id`）**保持不变**，用户配置不丢。

---

### 2. 完整文件列表（相对 `ovanth-web/`）

图例：🆕 新建　✏️ 修改　🗑 删除　⛔ 不动

#### 2.1 工程配置层（7）
| 路径 | 动作 | 说明 |
|---|---|---|
| `package.json` | ✏️ | 新增 4 个依赖（见 §6） |
| `tailwind.config.js` | 🆕 | 设计令牌（见 §3） |
| `postcss.config.js` | 🆕 | tailwindcss + autoprefixer |
| `vite.config.ts` | ✏️ | 追加 `resolve.alias: { '@': '/src' }`；proxy 不动 |
| `tsconfig.json` | ✏️ | 追加 `baseUrl: "."` + `paths: { "@/*": ["src/*"] }` |
| `index.html` | ✏️ | `<body class="...">` + 可选 `<meta name="theme-color">` |
| `src/vite-env.d.ts` | ⛔ | 不动 |

#### 2.2 入口与路由（4）
| 路径 | 动作 | 说明 |
|---|---|---|
| `src/main.tsx` | ✏️ | `import './index.css'`（原 `styles.css`）；渲染 `<App />` |
| `src/index.css` | 🆕 | `@tailwind base/components/utilities` + 全局 base（字体、滚动条、`::selection`、`code/pre` 字体栈） |
| `src/styles.css` | 🗑 | 删除 |
| `src/App.tsx` | ✏️ | **由 1668 行 → 约 20 行**：Provider 组合壳 + `<RouterProvider router={router} />` |
| `src/router.tsx` | 🆕 | `createBrowserRouter` 路由表（见 §4.3） |

#### 2.3 基础设施：常量 / 工具 / 上下文 / Hooks（11）
| 路径 | 动作 | 说明 |
|---|---|---|
| `src/constants/options.ts` | 🆕 | 从 `App.tsx` L43–L196 平移：`DEFAULT_API_BASE`、`STORAGE_KEY`、`TENANT_OPTIONS`、`APPLICATION_OPTIONS`、`INTENT_OPTIONS`、`TASK_STATUS_OPTIONS`、`SKILL_TYPE_OPTIONS`、`SKILL_PRESETS`、`MODEL_PRESETS`、`MODEL_PROVIDER_OPTIONS`、`MAX_TOKENS_OPTIONS`、`TEMPERATURE_OPTIONS`、`TIMEOUT_OPTIONS`、`TOOL_POLICY_OPTIONS`、`FIELD_LABELS`、`SKILL_VERSION_OPTIONS`（v1/v2/v3）、`PAGE_SIZE_OPTIONS`（10/20/50/100） |
| `src/constants/nav.ts` | 🆕 | 侧边栏导航元数据（key/path/label/desc/icon/group） |
| `src/lib/format.ts` | 🆕 | 平移 `formatTime` `formatBytes` `friendlyData` `pretty` `optionLabel` `numberOptionLabel` `friendlyError` |
| `src/lib/list.ts` | 🆕 | 平移 `matchesSearch` `pageSlice` |
| `src/lib/storage.ts` | 🆕 | 平移 `loadStorage` `saveStorage` |
| `src/lib/cn.ts` | 🆕 | 手写 `cn(...args)` class 合并（不引 clsx） |
| `src/context/ConsoleContext.tsx` | 🆕 | `apiBase` / `token` / `tenantId` / `health` + `refreshHealth()` + 派生 `ctx: RequestCtx` |
| `src/context/ToastContext.tsx` | 🆕 | `notify(text, kind)`，5s 自动关闭（与原行为一致），支持多条堆叠 |
| `src/context/ListViewContext.tsx` | 🆕 | `Record<ListTabKey, ListViewState>`，保证切页不丢搜索/分页（等价原行为） |
| `src/hooks/useListView.ts` | 🆕 | `useListView(key, rows, searchFields)` → `{ state, setState, filtered, items, pageCount, currentPage, start, end }` |
| `src/hooks/useAsyncAction.ts` | 🆕 | 包裹异步动作：`loading` + `try/catch → notify(friendlyError(e),'err')`，消灭 30 处重复 try/catch |

#### 2.4 服务层（5）
| 路径 | 动作 | 说明 |
|---|---|---|
| `src/services/types.ts` | 🆕 | `RequestCtx = { apiBase; token; tenantId }` |
| `src/services/taskService.ts` | 🆕 | `listTasks` `getTask` `confirmTask` `listSessionTasks` |
| `src/services/skillService.ts` | 🆕 | `listSkills` `listSkillVersions` `saveSkill` `publishSkill` `setSkillEnabled` `deleteSkillVersion` `listBindings` `saveBinding` `resolveSkill` |
| `src/services/fileService.ts` | 🆕 | `listFiles` `uploadFiles` `updateFile` `deleteFile` `downloadFile` `previewSkillImport` `importSkills` |
| `src/services/platformService.ts` | 🆕 | `listProviders` `saveProvider` `getConfig` `getHealth` |

#### 2.5 布局层（6）
| 路径 | 动作 | 说明 |
|---|---|---|
| `src/layout/AppLayout.tsx` | 🆕 | `flex` 双栏：`<Sidebar />` + `(<Header /> + <main><Outlet /></main>)`；含移动端抽屉式侧栏 |
| `src/layout/Sidebar.tsx` | 🆕 | 品牌区 + 分组导航 + 底部健康状态 + 折叠按钮 |
| `src/layout/SidebarNavItem.tsx` | 🆕 | `NavLink` 封装，active 态样式 |
| `src/layout/Header.tsx` | 🆕 | 面包屑 + 空间(租户)切换 + 健康胶囊 + 刷新按钮 + 设置按钮 |
| `src/layout/SettingsDialog.tsx` | 🆕 | 承接原 toolbar：接口地址 / 控制口令 / 空间 → 保存并刷新当前页 |
| `src/layout/PageHeader.tsx` | 🆕 | 页面级标题 + 描述 + 右侧操作插槽（各 page 复用） |

#### 2.6 UI 原语组件（22）
| 路径 | 说明 |
|---|---|
| `src/components/ui/Button.tsx` | variant: `primary`\|`secondary`\|`ghost`\|`outline`\|`danger`\|`success`；size: `sm`\|`md`；`loading`/`icon` |
| `src/components/ui/IconButton.tsx` | 方形图标按钮 |
| `src/components/ui/Card.tsx` | `Card` / `CardHeader` / `CardBody` / `CardFooter` |
| `src/components/ui/StatCard.tsx` | 统计卡（label / value / hint / tone / icon） |
| `src/components/ui/DataTable.tsx` | 泛型表格：`columns` 驱动，sticky thead、zebra、hover、`rowKey`、`selectedKey`、`empty` |
| `src/components/ui/Pagination.tsx` | 上一页/下一页 + `x-y / total` + `page / pageCount` |
| `src/components/ui/SearchBar.tsx` | 搜索框 + 每页条数 Select + `<Pagination/>`（= 原 `renderListControls` 的组件化） |
| `src/components/ui/StatusTag.tsx` | tone: `neutral`\|`info`\|`success`\|`warning`\|`danger`；`size` |
| `src/components/ui/Chip.tsx` | 小标签（"当前"/"默认"） |
| `src/components/ui/Input.tsx` | 含 `prefixIcon`、`invalid` 态 |
| `src/components/ui/Textarea.tsx` | 自动最小高度 84px（对齐原样式） |
| `src/components/ui/Select.tsx` | 原生 `<select>` + 自绘箭头 |
| `src/components/ui/Checkbox.tsx` | label 内联 |
| `src/components/ui/Switch.tsx` | 用于"启用/停用"开关 |
| `src/components/ui/Field.tsx` | `label` + `hint` + 子控件的表单行容器 |
| `src/components/ui/Modal.tsx` | Portal + 遮罩 + ESC + focus trap；size `sm/md/lg` |
| `src/components/ui/Drawer.tsx` | 右侧抽屉（详情用） |
| `src/components/ui/ConfirmDialog.tsx` | + `useConfirm()`，**替换 `window.confirm`** |
| `src/components/ui/Toaster.tsx` | 右下角堆叠 toast（ok/err），对齐原 5s 自动关闭 |
| `src/components/ui/EmptyState.tsx` | 图标 + 文案 + 可选操作 |
| `src/components/ui/Spinner.tsx` | 加载态 |
| `src/components/ui/CodeBlock.tsx` | `<pre>` 美化 + 复制按钮（浅色代码底） |
| `src/components/ui/DescriptionList.tsx` | 键值网格（= 原 `.kv`），`columns` 可 1/2 列 |
| `src/components/ui/Dropzone.tsx` | 拖拽上传（drag active 态） + 隐藏 `<input multiple>` |
| `src/components/ui/icons.tsx` | 内联 SVG 图标集 |

> 计数：ui 目录共 25 个文件（含 icons.tsx / DescriptionList.tsx / Dropzone.tsx）。

#### 2.7 业务组件（15）
| 路径 | 职责 |
|---|---|
| `src/components/business/TaskStatusTag.tsx` | 任务状态 → tone 映射（PENDING/RUNNING/DONE/CONFIRMED/FAILED/REJECTED） |
| `src/components/business/TaskTable.tsx` | 任务表格 + 行操作（查看/通过/驳回） |
| `src/components/business/TaskDetailPanel.tsx` | 详情：DescriptionList(8 项) + 输入内容 + 补充信息 |
| `src/components/business/TaskDetailDrawer.tsx` | `Drawer` + `TaskDetailPanel`（会话页复用） |
| `src/components/business/SkillTable.tsx` | 能力列表 + 4 个行操作 |
| `src/components/business/SkillVersionTable.tsx` | 版本历史 + 4 个行操作 + 编辑中高亮 |
| `src/components/business/SkillForm.tsx` | 新增/编辑能力表单（含 preset 联动） |
| `src/components/business/SkillResolvePanel.tsx` | 能力匹配 4 选择器 + 结果 CodeBlock |
| `src/components/business/BindingForm.tsx` | 接入业务表单 |
| `src/components/business/BindingTable.tsx` | 当前接入表格 |
| `src/components/business/FileUploader.tsx` | `Dropzone` + 选择文件 + 刷新 |
| `src/components/business/FileTable.tsx` | 文件列表 + 4 个行操作 |
| `src/components/business/FileDetailPanel.tsx` | 文件详情 + 编辑表单 |
| `src/components/business/SkillImportPanel.tsx` | 预览/清空/导入 + 候选勾选表格 + 已选计数 |
| `src/components/business/ProviderTable.tsx` | 模型列表 |
| `src/components/business/ProviderForm.tsx` | 新增/更新模型表单 |

#### 2.8 页面（8）
| 路径 | 对应原 tab |
|---|---|
| `src/pages/OverviewPage.tsx` | 原 hero 的 4 张统计卡独立成"总览"（`/`，可选，默认重定向到 `/tasks` 时也保留卡片在任务页顶部——见 §4.4 决策） |
| `src/pages/TasksPage.tsx` | `tasks` |
| `src/pages/SkillsPage.tsx` | `skills` |
| `src/pages/FilesPage.tsx` | `files` |
| `src/pages/ProvidersPage.tsx` | `providers` |
| `src/pages/SessionPage.tsx` | `session` |
| `src/pages/ConfigPage.tsx` | `config` |
| `src/pages/NotFoundPage.tsx` | 404 |

**文件总计：约 76 个（新建 68 / 修改 7 / 删除 1）**

---

### 3. Tailwind 设计令牌（`tailwind.config.js`）

调性：**现代浅色 SaaS**（Vercel / shadcn 控制台质感）——大留白、1px 冷灰描边、12px 圆角、极轻阴影、蓝色单一主色。

```js
// tailwind.config.js
/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        brand: {
          50:'#eff6ff', 100:'#dbeafe', 200:'#bfdbfe', 300:'#93c5fd',
          400:'#60a5fa', 500:'#3b82f6', 600:'#2563eb', /* 主色 */
          700:'#1d4ed8', 800:'#1e40af', 900:'#1e3a8a',
        },
        canvas:   '#f7f8fa',   // 页面底色
        surface:  '#ffffff',   // 卡片
        subtle:   '#f9fafb',   // 表头 / 次级块
        muted:    '#f3f4f6',   // hover 底
        line: {
          DEFAULT:'#e5e7eb',   // 描边
          strong: '#d1d5db',
          soft:   '#f0f1f3',
        },
        ink: {                 // 文本层级
          900:'#111827',       // 标题
          700:'#374151',       // 正文
          500:'#6b7280',       // 次要 / 表头
          400:'#9ca3af',       // 占位 / 禁用
          0:  '#ffffff',
        },
        success: { DEFAULT:'#16a34a', soft:'#f0fdf4', ring:'#bbf7d0' },
        warning: { DEFAULT:'#d97706', soft:'#fffbeb', ring:'#fde68a' },
        danger:  { DEFAULT:'#dc2626', soft:'#fef2f2', ring:'#fecaca' },
        info:    { DEFAULT:'#2563eb', soft:'#eff6ff', ring:'#bfdbfe' },
      },
      borderRadius: {
        sm:'6px', DEFAULT:'8px', md:'10px', lg:'12px', xl:'14px', '2xl':'18px',
      },
      boxShadow: {
        xs:    '0 1px 2px 0 rgba(16,24,40,0.04)',
        card:  '0 1px 3px 0 rgba(16,24,40,0.06), 0 1px 2px -1px rgba(16,24,40,0.04)',
        pop:   '0 8px 24px -4px rgba(16,24,40,0.10), 0 4px 8px -4px rgba(16,24,40,0.06)',
        modal: '0 24px 48px -12px rgba(16,24,40,0.18)',
        focus: '0 0 0 3px rgba(37,99,235,0.16)',
      },
      fontFamily: {
        sans: ['Inter','-apple-system','BlinkMacSystemFont','"Segoe UI"','"PingFang SC"','"Microsoft YaHei"','sans-serif'],
        mono: ['"SF Mono"','Menlo','Consolas','"Liberation Mono"','monospace'],
      },
      fontSize: {
        '2xs':['11px','16px'], xs:['12px','18px'], sm:['13px','20px'],
        base:['14px','22px'], md:['15px','24px'], lg:['16px','24px'],
        xl:['18px','28px'], '2xl':['22px','30px'], '3xl':['28px','36px'],
      },
      spacing: { 'sidebar':'240px', 'sidebar-sm':'64px', 'header':'56px' },
      zIndex: { drawer:'40', modal:'50', toast:'60' },
      transitionDuration: { DEFAULT:'150ms' },
      keyframes: {
        'fade-in':  { from:{opacity:'0'}, to:{opacity:'1'} },
        'slide-up': { from:{opacity:'0',transform:'translateY(8px)'}, to:{opacity:'1',transform:'translateY(0)'} },
        'slide-in-right': { from:{transform:'translateX(100%)'}, to:{transform:'translateX(0)'} },
      },
      animation: {
        'fade-in':'fade-in .15s ease-out',
        'slide-up':'slide-up .18s ease-out',
        'slide-in-right':'slide-in-right .22s cubic-bezier(.32,.72,0,1)',
      },
    },
  },
  plugins: [],
};
```

#### 3.1 令牌使用约定（工程师必读）

| 场景 | 类名 |
|---|---|
| 页面底 | `bg-canvas` |
| 卡片 | `bg-surface border border-line rounded-lg shadow-card` |
| 卡片内边距 | `p-5`（桌面）/ `p-4`（移动） |
| 表头 | `bg-subtle text-ink-500 text-xs font-medium` |
| 表格行 hover | `hover:bg-subtle` |
| 表格分隔 | `border-b border-line-soft` |
| 主按钮 | `bg-brand-600 text-ink-0 hover:bg-brand-700 shadow-xs` |
| 次按钮 | `bg-surface border border-line text-ink-700 hover:bg-subtle` |
| 幽灵按钮 | `text-ink-500 hover:bg-muted hover:text-ink-900` |
| 危险按钮 | `text-danger border border-danger/30 hover:bg-danger-soft` |
| 输入框 | `h-9 px-3 rounded border border-line bg-surface text-ink-900 placeholder:text-ink-400 focus:border-brand-500 focus:shadow-focus` |
| 焦点 | 一律 `focus:outline-none focus:shadow-focus`（不用浏览器默认 outline） |
| 状态标签 | `bg-{tone}-soft text-{tone} ring-1 ring-inset ring-{tone}-ring px-2 py-0.5 rounded-full text-2xs font-medium` |
| 圆角规范 | 按钮/输入 `rounded`(8) · 卡片 `rounded-lg`(12) · 弹窗 `rounded-xl`(14) · 标签 `rounded-full` |

#### 3.2 状态色映射表（`StatusTag` / `TaskStatusTag`）

| 业务状态 | 中文 | tone |
|---|---|---|
| `PENDING` | 等待中 | `neutral` |
| `RUNNING` | 处理中 | `info` |
| `DONE` | 已完成 | `success` |
| `CONFIRMED` | 已通过 | `success` |
| `FAILED` | 异常 | `danger` |
| `REJECTED` | 已驳回 | `danger` |
| 启用 / enabled=true | 启用 | `success` |
| 停用 / enabled=false | 停用 | `neutral` |
| 可导入 valid=true | 可导入 | `success` |
| 需要修正 valid=false | 需要修正 | `warning` |
| 平台状态 正常 / 异常 | — | `success` / `danger` |

---

### 4. 布局与路由设计

#### 4.1 整体骨架

```
┌────────────┬──────────────────────────────────────────────────────┐
│            │ Header (h-header 56px, bg-surface, border-b)         │
│  Sidebar   │  面包屑 Ovanth / 任务记录    [空间▾][● 正常][刷新][⚙] │
│  240px     ├──────────────────────────────────────────────────────┤
│  bg-white  │ main  (bg-canvas, overflow-auto, p-6, max-w-[1440px]) │
│  border-r  │   ┌── PageHeader ──────────────────────────────┐     │
│            │   │ H1 任务记录  · 描述文案       [主操作按钮]  │     │
│  ▸ 工作台  │   └────────────────────────────────────────────┘     │
│    总览    │   ┌── StatCard ×4 (grid-cols-4 gap-4) ─────────┐     │
│    任务记录│   └────────────────────────────────────────────┘     │
│    会话历史│   ┌── Card: 列表 ──────────┐ ┌── Card: 详情 ──┐     │
│  ▸ 能力资产│   │ SearchBar / DataTable  │ │ Description... │     │
│    能力中心│   └────────────────────────┘ └────────────────┘     │
│    文件中心│                                                      │
│  ▸ 平台设置│                                                      │
│    模型设置│                                                      │
│    平台信息│                                                      │
│            │                                                      │
│ ─────────  │                                                      │
│ ● 服务正常 │                                                      │
└────────────┴──────────────────────────────────────────────────────┘
                                            [Toaster 右下角 z-60]
```

#### 4.2 侧边栏导航（`src/constants/nav.ts`）

| 分组 | key | label | path | 描述（tooltip/PageHeader 用） | icon |
|---|---|---|---|---|---|
| 工作台 | `overview` | 总览 | `/overview` | 平台运行概况与关键指标 | `LayoutGrid` |
| 工作台 | `tasks` | 任务记录 | `/tasks` | 查看任务执行结果并进行人工确认 | `ListChecks` |
| 工作台 | `session` | 会话历史 | `/session` | 按会话编号追溯完整任务链路 | `MessageSquare` |
| 能力资产 | `skills` | 能力中心 | `/skills` | 管理业务能力、版本发布与业务接入 | `Sparkles` |
| 能力资产 | `files` | 文件中心 | `/files` | 上传文件并从文件导入业务能力 | `Folder` |
| 平台设置 | `providers` | 模型设置 | `/providers` | 配置模型服务地址、密钥与生成参数 | `Cpu` |
| 平台设置 | `config` | 平台信息 | `/config` | 查看当前生效配置与外部系统状态 | `Settings2` |

- 侧栏顶部品牌：`O` 方块（`bg-brand-600 text-white rounded-md`）+ 「Ovanth 控制台」+ 版本号小字。
- 底部：健康状态胶囊（绿点/红点 + 文案）。
- 折叠态 `w-sidebar-sm`（64px）只留图标；`<lg` 断点转为遮罩抽屉。

#### 4.3 路由表（`src/router.tsx`）

| path | 元素 | 说明 |
|---|---|---|
| `/` | `<Navigate to="/tasks" replace />` | 默认入口（等价原 `tab='tasks'`） |
| `/` (layout) | `<AppLayout />` | 所有页面共享壳 |
| `/overview` | `<OverviewPage />` | 统计卡 + 快捷入口 |
| `/tasks` | `<TasksPage />` | 支持 `?taskId=xxx` 深链选中详情 |
| `/skills` | `<SkillsPage />` | 支持 `?skillKey=xxx` 深链选中版本 |
| `/files` | `<FilesPage />` | 支持 `?fileId=xxx` |
| `/providers` | `<ProvidersPage />` | |
| `/session` | `<SessionPage />` | 支持 `?sessionId=xxx` |
| `/config` | `<ConfigPage />` | |
| `*` | `<NotFoundPage />` | |

> 使用 `createBrowserRouter`。因 Vite dev server 默认支持 history fallback，无需额外配置；生产部署需 nginx `try_files $uri /index.html`（见 §待明确事项）。

#### 4.4 关键交互映射（保证功能零删减）

| 原实现 | 新实现 | 是否等价 |
|---|---|---|
| `tab` 状态切换 | `NavLink` 路由跳转 | ✅ 等价 + 增强（URL 可分享） |
| hero 里 4 张统计卡 | 保留在 **`/tasks` 页顶部**（数据源同为 `tasks`），同时 `/overview` 页也展示一份 | ✅ 不丢失 |
| toolbar 的 apiBase/token/tenant + 保存设置 | Header ⚙ → `SettingsDialog`（apiBase / token）；tenant 提到 Header 常驻下拉 | ✅ 等价 |
| toolbar 的「刷新当前页」 | Header 刷新图标按钮，调用当前页 `reload()`（通过 `PageRefreshContext` 注册） | ✅ 等价 |
| `useEffect([tab])` 切 tab 触发刷新 | 各 page 内 `useEffect([], [tenantId, apiBase, token])` 挂载即拉数据 | ✅ 等价 |
| `window.confirm('确定删除...')` | `useConfirm()` → `ConfirmDialog`（标题/描述/危险按钮） | ✅ 增强 |
| 会话页「查看」→ 只改 `taskDetail`（不切 tab，用户看不到） | 会话页「查看」→ 打开 `TaskDetailDrawer` 就地展示 | ✅ 增强（修复原可用性缺陷） |
| `toast` 单条 | `Toaster` 多条堆叠，仍 5s 自动关闭 | ✅ 增强 |
| `.selected-row` 高亮 | `DataTable` 的 `selectedKey` prop | ✅ 等价 |
| `skillFormRef.scrollIntoView` | 保留（`SkillsPage` 持 ref 传给 `SkillForm`） | ✅ 等价 |

---

### 5. 组件拆解与 Props 草拟

#### 5.1 UI 原语

```ts
// Button
type ButtonProps = React.ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: 'primary'|'secondary'|'ghost'|'outline'|'danger'|'success';
  size?: 'sm'|'md';
  loading?: boolean;
  icon?: React.ReactNode;
  block?: boolean;
};

// Card
type CardProps = { title?: React.ReactNode; extra?: React.ReactNode;
                   padded?: boolean; className?: string; children: React.ReactNode };

// StatCard
type StatCardProps = { label: string; value: React.ReactNode; hint?: string;
                       tone?: 'neutral'|'info'|'success'|'danger'; icon?: React.ReactNode;
                       onClick?: () => void };

// DataTable —— 项目里最重要的复用组件
type Column<T> = {
  key: string;
  title: React.ReactNode;
  width?: number|string;
  align?: 'left'|'right'|'center';
  nowrap?: boolean;
  render: (row: T, index: number) => React.ReactNode;
};
type DataTableProps<T> = {
  columns: Column<T>[];
  rows: T[];
  rowKey: (row: T) => string;
  selectedKey?: string;                 // 高亮行（原 .selected-row）
  onRowClick?: (row: T) => void;
  loading?: boolean;
  empty?: React.ReactNode;              // 空态（原 .empty）
  size?: 'sm'|'md';
  stickyHeader?: boolean;
};

// SearchBar（= 原 renderListControls）
type SearchBarProps = {
  value: string;
  onChange: (v: string) => void;
  placeholder: string;
  pageSize: number;
  onPageSizeChange: (n: number) => void;
  total: number; start: number; end: number;
  currentPage: number; pageCount: number;
  onPageChange: (p: number) => void;
  actions?: React.ReactNode;            // 右侧额外操作（如状态筛选、刷新）
};

// StatusTag
type Tone = 'neutral'|'info'|'success'|'warning'|'danger';
type StatusTagProps = { tone?: Tone; children: React.ReactNode; size?: 'sm'|'md'; dot?: boolean };

// Modal / Drawer / ConfirmDialog
type ModalProps = { open: boolean; onClose: () => void; title?: React.ReactNode;
                    footer?: React.ReactNode; size?: 'sm'|'md'|'lg'; children: React.ReactNode };
type DrawerProps = { open: boolean; onClose: () => void; title?: React.ReactNode;
                     width?: number; children: React.ReactNode };
type ConfirmOptions = { title: string; description?: React.ReactNode;
                        confirmText?: string; cancelText?: string; tone?: 'danger'|'primary' };
declare function useConfirm(): (opts: ConfirmOptions) => Promise<boolean>;

// DescriptionList（= 原 .kv）
type DescItem = { label: string; value: React.ReactNode };
type DescriptionListProps = { items: DescItem[]; columns?: 1|2; labelWidth?: number };

// Dropzone
type DropzoneProps = { onFiles: (files: FileList|File[]) => void; multiple?: boolean;
                       title?: string; hint?: string; actions?: React.ReactNode; disabled?: boolean };

// CodeBlock
type CodeBlockProps = { value: unknown; maxHeight?: number; copyable?: boolean };  // 内部走 pretty()

// Toaster / useToast
type ToastKind = 'ok'|'err';
declare function useToast(): { notify: (text: string, kind?: ToastKind) => void };
```

#### 5.2 业务组件

```ts
// TaskTable
type TaskTableProps = {
  rows: TaskItem[]; selectedKey?: string;
  onView: (taskId: string) => void;
  onConfirm: (taskId: string, confirmed: boolean) => void;   // DONE 状态才渲染通过/驳回
  loading?: boolean;
};

// TaskDetailPanel
type TaskDetailPanelProps = { detail: TaskDetail | null };

// SkillTable
type SkillTableProps = {
  rows: SkillItem[];
  onOpenVersions: (skillKey: string) => void;
  onToggleEnabled: (item: SkillItem, enabled: boolean) => void;
  onPublish: (skillKey: string, version: string) => void;
  onDelete: (item: SkillItem) => void;
};

// SkillVersionTable
type SkillVersionTableProps = SkillTableProps & {
  editingKey: string;                       // `${skillKey}@${version}`
  onEdit: (item: SkillItem) => void;
};

// SkillForm
type SkillFormValue = {
  skillKey: string; skillName: string; skillType: string; version: string;
  description: string; instruction: string; toolPolicy: string;
  enabled: boolean; defaultSkill: boolean;
};
type SkillFormProps = {
  value: SkillFormValue;
  onChange: (patch: Partial<SkillFormValue>) => void;
  onPresetChange: (skillKey: string) => void;   // applySkillPreset
  onSubmit: () => void;
  editingKey: string;                            // 决定标题「编辑能力 x@v」/「新增或更新能力」
  skillOptions: { value: string; label: string }[];
  submitting?: boolean;
  containerRef?: React.Ref<HTMLDivElement>;      // scrollIntoView
};

// SkillResolvePanel
type SkillResolvePanelProps = {
  form: { applicationId: string; intent: string; skillKey: string; skillVersion: string };
  onChange: (patch: Partial<SkillResolvePanelProps['form']>) => void;
  onResolve: () => void;
  result: SkillResolveResponse | null;
  skillOptions: { value: string; label: string }[];
  loading?: boolean;
};

// BindingForm / BindingTable
type BindingFormValue = { applicationId: string; intent: string; skillKey: string;
                          bindConfig: string; enabled: boolean; defaultBinding: boolean };
type BindingFormProps = { value: BindingFormValue; onChange: (p: Partial<BindingFormValue>) => void;
                          onSubmit: () => void; skillOptions: {value:string;label:string}[]; submitting?: boolean };
type BindingTableProps = { rows: BindingItem[] };

// FileUploader / FileTable / FileDetailPanel / SkillImportPanel
type FileUploaderProps = { onUpload: (files: FileList|File[]) => void; onRefresh: () => void; uploading?: boolean };
type FileTableProps = {
  rows: FileItem[]; selectedKey?: string;
  onEdit: (fileId: string) => void;
  onImport: (file: FileItem) => void;
  onDownload: (file: FileItem) => void;
  onDelete: (fileId: string) => void;
  importing?: boolean;
};
type FileFormValue = { displayName: string; description: string; tags: string; enabled: boolean };
type FileDetailPanelProps = { file: FileItem | null; form: FileFormValue;
                              onChange: (p: Partial<FileFormValue>) => void; onSubmit: () => void; saving?: boolean };
type SkillImportPanelProps = {
  items: FileSkillPreviewItem[];
  selection: Record<string, boolean>;
  onToggle: (index: number, checked: boolean) => void;
  onPreview: () => void; onClear: () => void; onImport: () => void;
  selectedCount: number; busy: boolean; disabled: boolean;
};

// ProviderTable / ProviderForm
type ProviderTableProps = { rows: ProviderItem[] };
type ProviderFormValue = {
  name: string; providerType: string; baseUrl: string; model: string; apiKey: string;
  maxTokens: number; temperature: number; timeoutSeconds: number;
  enabled: boolean; defaultProvider: boolean;
};
type ProviderFormProps = { value: ProviderFormValue; onChange: (p: Partial<ProviderFormValue>) => void;
                           onModelPreset: (model: string) => void; onSubmit: () => void; submitting?: boolean };
```

---

### 6. 数据结构与接口（Class Diagram）

```mermaid
classDiagram
    class RequestCtx {
        +string apiBase
        +string token
        +string tenantId
    }

    class ConsoleContextValue {
        +string apiBase
        +string token
        +string tenantId
        +string health
        +RequestCtx ctx
        +setApiBase(v: string) void
        +setToken(v: string) void
        +setTenantId(v: string) void
        +refreshHealth() Promise~void~
    }

    class ToastContextValue {
        +ToastEntry[] toasts
        +notify(text: string, kind: ToastKind) void
        +dismiss(id: string) void
    }

    class ListViewState {
        +string search
        +number page
        +number pageSize
    }

    class ListViewContextValue {
        +Record~ListTabKey,ListViewState~ views
        +update(key: ListTabKey, patch: Partial~ListViewState~) void
    }

    class TaskService {
        +listTasks(ctx: RequestCtx, status: string, limit: number) Promise~TaskItem[]~
        +getTask(ctx: RequestCtx, taskId: string) Promise~TaskDetail~
        +confirmTask(ctx: RequestCtx, taskId: string, confirmed: boolean) Promise~void~
        +listSessionTasks(ctx: RequestCtx, sessionId: string, limit: number) Promise~TaskItem[]~
    }

    class SkillService {
        +listSkills(ctx: RequestCtx) Promise~SkillItem[]~
        +listSkillVersions(ctx: RequestCtx, skillKey: string) Promise~SkillItem[]~
        +saveSkill(ctx: RequestCtx, form: SkillFormValue) Promise~void~
        +publishSkill(ctx: RequestCtx, skillKey: string, version: string) Promise~void~
        +setSkillEnabled(ctx: RequestCtx, skillKey: string, version: string, enabled: boolean) Promise~void~
        +deleteSkillVersion(ctx: RequestCtx, skillKey: string, version: string) Promise~void~
        +listBindings(ctx: RequestCtx, applicationId: string) Promise~BindingItem[]~
        +saveBinding(ctx: RequestCtx, form: BindingFormValue) Promise~void~
        +resolveSkill(ctx: RequestCtx, form: SkillResolveForm) Promise~SkillResolveResponse~
    }

    class FileService {
        +listFiles(ctx: RequestCtx) Promise~FileItem[]~
        +uploadFiles(ctx: RequestCtx, files: File[]) Promise~FileItem[]~
        +updateFile(ctx: RequestCtx, fileId: string, form: FileFormValue) Promise~void~
        +deleteFile(ctx: RequestCtx, fileId: string) Promise~void~
        +downloadFile(ctx: RequestCtx, file: FileItem) Promise~void~
        +previewSkillImport(ctx: RequestCtx, fileId: string) Promise~FileSkillPreviewResponse~
        +importSkills(ctx: RequestCtx, fileId: string, items: FileSkillImportItem[]) Promise~ImportResult~
    }

    class PlatformService {
        +listProviders(ctx: RequestCtx) Promise~ProviderItem[]~
        +saveProvider(ctx: RequestCtx, form: ProviderFormValue) Promise~void~
        +getConfig(ctx: RequestCtx) Promise~ConfigResponse~
        +getHealth(apiBase: string) Promise~string~
    }

    class ApiClient {
        +apiFetch(baseUrl, path, options) Promise~T~
        +apiFetchBlob(baseUrl, path, options) Promise~Blob~
        +apiFetchText(baseUrl, path, options) Promise~string~
    }

    class AppLayout {
        +render() JSX
    }
    class Sidebar {
        +NavGroup[] groups
        +boolean collapsed
    }
    class Header {
        +string[] breadcrumb
        +onRefresh() void
        +onOpenSettings() void
    }

    class TasksPage {
        -TaskItem[] tasks
        -TaskDetail taskDetail
        -string taskStatus
        +reload() Promise~void~
        +loadTask(taskId: string) Promise~void~
        +confirm(taskId: string, ok: boolean) Promise~void~
    }
    class SkillsPage {
        -SkillItem[] skills
        -SkillItem[] skillVersions
        -BindingItem[] bindings
        -SkillFormValue skillForm
        -BindingFormValue bindingForm
        -string editingSkillVersion
        +reload() Promise~void~
        +loadVersions(skillKey: string) Promise~void~
    }
    class FilesPage {
        -FileItem[] files
        -FileItem selectedFile
        -FileSkillPreviewItem[] preview
        +reload() Promise~void~
    }
    class ProvidersPage {
        -ProviderItem[] providers
        -ProviderFormValue providerForm
        +reload() Promise~void~
    }
    class SessionPage {
        -string sessionId
        -TaskItem[] sessionTasks
        +reload() Promise~void~
    }
    class ConfigPage {
        -ConfigResponse config
        +reload() Promise~void~
    }

    class DataTable~T~ {
        +Column~T~[] columns
        +T[] rows
        +rowKey(row: T) string
        +string selectedKey
    }
    class SearchBar
    class StatusTag
    class Modal
    class Drawer
    class ConfirmDialog
    class Toaster
    class DescriptionList
    class Dropzone
    class CodeBlock

    ConsoleContextValue --> RequestCtx : 派生
    TaskService ..> ApiClient : 使用
    SkillService ..> ApiClient : 使用
    FileService ..> ApiClient : 使用
    PlatformService ..> ApiClient : 使用

    AppLayout *-- Sidebar
    AppLayout *-- Header
    AppLayout ..> TasksPage : Outlet
    AppLayout ..> SkillsPage : Outlet
    AppLayout ..> FilesPage : Outlet
    AppLayout ..> ProvidersPage : Outlet
    AppLayout ..> SessionPage : Outlet
    AppLayout ..> ConfigPage : Outlet

    TasksPage ..> TaskService
    TasksPage ..> ConsoleContextValue
    TasksPage ..> ListViewContextValue
    TasksPage ..> ToastContextValue
    TasksPage *-- DataTable
    TasksPage *-- SearchBar
    TasksPage *-- DescriptionList
    TasksPage *-- CodeBlock

    SkillsPage ..> SkillService
    SkillsPage *-- DataTable
    SkillsPage *-- ConfirmDialog

    FilesPage ..> FileService
    FilesPage *-- Dropzone
    FilesPage *-- DataTable

    ProvidersPage ..> PlatformService
    SessionPage ..> TaskService
    SessionPage *-- Drawer
    ConfigPage ..> PlatformService

    DataTable ..> StatusTag
    Modal <|-- ConfirmDialog
    ToastContextValue --> Toaster : 渲染
```

---

### 7. 程序调用流程（Sequence Diagram）

```mermaid
sequenceDiagram
    autonumber
    participant U as 用户
    participant M as main.tsx
    participant A as App(Providers)
    participant R as router
    participant L as AppLayout
    participant CC as ConsoleContext
    participant TP as TasksPage
    participant LV as ListViewContext
    participant TS as taskService
    participant API as api.ts(apiFetch)
    participant BE as 后端 /api
    participant TC as ToastContext

    Note over M,A: ① 应用启动
    U->>M: 打开 /
    M->>A: render App
    A->>CC: ConsoleProvider 初始化(localStorage 读取 apiBase/token/tenantId)
    A->>TC: ToastProvider
    A->>LV: ListViewProvider
    A->>R: RouterProvider
    R->>L: 匹配 "/" → Navigate("/tasks") → AppLayout
    L->>CC: useConsole()
    CC->>BE: GET {root}/actuator/health
    BE-->>CC: {status:"UP"}
    CC-->>L: health="正常"
    L->>TP: <Outlet/> 渲染 TasksPage

    Note over TP,BE: ② 任务列表首屏
    TP->>TP: useEffect([apiBase,token,tenantId])
    TP->>TS: listTasks(ctx, status="", limit=200)
    TS->>API: apiFetch(apiBase,"/console/tasks?limit=200",{token,tenantId})
    API->>BE: GET /api/console/tasks?limit=200
    BE-->>API: TaskItem[]
    API-->>TS: TaskItem[]
    TS-->>TP: tasks
    alt tasks 非空 且 无 taskDetail
        TP->>TS: getTask(ctx, tasks[0].taskId)
        TS->>API: apiFetch("/console/tasks/{id}")
        API->>BE: GET /api/console/tasks/{id}
        BE-->>TP: TaskDetail
    end
    TP->>LV: useListView('tasks', tasks, [...searchFields])
    LV-->>TP: {items, pageCount, currentPage, start, end}
    TP-->>U: StatCard×4 + SearchBar + DataTable + TaskDetailPanel

    Note over U,BE: ③ 搜索与分页（纯前端）
    U->>TP: 输入搜索词
    TP->>LV: update('tasks',{search, page:1})
    LV-->>TP: 重新计算 filtered/pageSlice
    TP-->>U: 表格即时更新（不发请求）

    Note over U,BE: ④ 人工确认任务
    U->>TP: 点击「通过」
    TP->>TS: confirmTask(ctx, taskId, true)
    TS->>API: apiFetch POST "/console/tasks/{id}/confirm" body {confirmed:true}
    API->>BE: POST
    BE-->>TS: 200
    TS-->>TP: ok
    TP->>TC: notify("已通过","ok")
    TC-->>U: Toaster 右下角提示(5s 自动关闭)
    TP->>TS: listTasks(...) 重新拉列表
    TP->>TS: getTask(...) 刷新当前详情

    Note over U,BE: ⑤ 删除能力版本（ConfirmDialog 替代 window.confirm）
    U->>TP: (SkillsPage) 点击「删除」
    TP->>TP: await confirm({title:"删除能力版本",tone:"danger"})
    alt 用户取消
        TP-->>U: 无操作
    else 用户确认
        TP->>TS: deleteSkillVersion(ctx, skillKey, version)
        TS->>BE: DELETE /api/console/skills/{key}/versions/{v}?tenantId=
        BE-->>TP: 200
        TP->>TC: notify("能力版本已删除","ok")
        TP->>TS: listSkills → 若该 skillKey 已不存在则回落到首个能力
        TP->>TS: listSkillVersions(fallbackKey)
        TP->>TS: listBindings(applicationId)
    end

    Note over U,BE: ⑥ 切换空间(tenant) —— 全局联动
    U->>L: Header 空间下拉 → team-a
    L->>CC: setTenantId('team-a')
    CC->>CC: localStorage.setItem('ovanth-tenant-id','team-a')
    CC-->>TP: ctx 变化触发所有 page 的 useEffect 重新拉数
    TP->>TS: listTasks(newCtx)
    TS-->>TP: 新空间数据

    Note over U,BE: ⑦ 错误统一处理
    TP->>TS: 任意调用
    TS->>BE: 请求
    BE-->>TS: HTTP 401
    TS-->>TP: throw Error("HTTP 401")
    TP->>TP: useAsyncAction catch
    TP->>TC: notify(friendlyError(e)="控制口令不正确","err")
    TC-->>U: 红色 Toast
```

---

### 8. 附录 A · 接口清单（**一律不改**，仅从 App.tsx 平移到 services）

| 模块 | 方法 | 路径 | 说明 |
|---|---|---|---|
| health | GET | `{root}/actuator/health` | root = apiBase 去掉尾部 `/api` |
| task | GET | `/console/tasks?status=&limit=200` | 列表 |
| task | GET | `/console/tasks/{taskId}` | 详情 |
| task | POST | `/console/tasks/{taskId}/confirm` | body `{confirmed}` |
| session | GET | `/console/sessions/{sessionId}/tasks?limit=50` | 会话任务 |
| skill | GET | `/console/skills?tenantId=` | 能力列表（**仅 token，无 X-Tenant-Id 头**） |
| skill | GET | `/console/skills/{key}/versions?tenantId=` | 版本列表 |
| skill | POST | `/console/skills?tenantId=` | 保存（body 含 `publishedAt: null`） |
| skill | POST | `/console/skills/{key}/publish?tenantId=` | body `{version}` |
| skill | PUT | `/console/skills/{key}/versions/{v}/enabled?tenantId=` | body `{enabled}` |
| skill | DELETE | `/console/skills/{key}/versions/{v}?tenantId=` | 删除版本 |
| binding | GET | `/console/skill-bindings?tenantId=&applicationId=` | |
| binding | POST | `/console/skill-bindings?tenantId=` | body = bindingForm |
| resolve | GET | `/ai/skills/resolve?applicationId=&intent=&skillKey=&skillVersion=&tenantId=` | **无 token / 无 tenant 头** |
| provider | GET | `/console/providers?tenantId=` | |
| provider | POST | `/console/providers?tenantId=` | body = providerForm |
| config | GET | `/console/config` | 带 token + tenant 头 |
| file | GET | `/console/files?tenantId=` | |
| file | POST | `/console/files?tenantId=` | **FormData**：`files`(多) + `description` + `tags` |
| file | PUT | `/console/files/{id}?tenantId=` | body = fileForm |
| file | DELETE | `/console/files/{id}?tenantId=` | |
| file | GET | `/console/files/{id}/download?tenantId=` | `apiFetchBlob` → createObjectURL 下载 |
| file | GET | `/console/files/{id}/skill-preview?tenantId=` | |
| file | POST | `/console/files/{id}/skill-import?tenantId=` | body `{items}` → `{imported}` |

> ⚠️ 注意：原代码中 header 的传递**并不统一**（有的传 `tenantId` 头、有的只传 query）。**services 层必须逐条照抄原有参数组合**，不要"统一优化"，否则可能触发后端鉴权/租户隔离差异。

---

### 9. 待明确事项（Anything UNCLEAR）

| # | 事项 | 现状/假设 | 影响 | 是否阻塞 |
|---|---|---|---|---|
| 1 | 生产环境部署方式 | 若用 nginx/静态托管，`createBrowserRouter` 需 `try_files $uri /index.html`；否则刷新 `/skills` 会 404 | 中 | 否（可先本地 dev 验证；备选降级 `createHashRouter`） |
| 2 | `SkillItem.version` 是否固定 v1/v2/v3 | 原代码表单里硬编码三个选项，但列表来自后端可能有任意版本号 | 低 | 否（**照抄原行为**，仍给 v1/v2/v3 下拉；后续可改为自由输入） |
| 3 | `/ai/skills/resolve` 不带 token | 原代码确实未传 token/tenant 头，仅 query 传 tenantId | 低 | 否（照抄） |
| 4 | `TENANT_OPTIONS` 硬编码为 default/team-a | 无租户列表接口 | 低 | 否（照抄；Header 下拉仍用该常量） |
| 5 | `ConfigResponse.toolGateway.tools` 为 `unknown` | 原 UI 未渲染 tools，只显示 discoverable 文案 | 低 | 否（照抄；可用 `CodeBlock` 增强展示，不改语义） |
| 6 | 是否需要暗色主题切换 | 本次目标是浅色 SaaS 风 | 低 | 否（令牌已语义化，未来加 `dark:` 变体成本低，本期**不做**） |
| 7 | 「总览」页是否为新增功能 | 原 hero 已有 4 张统计卡，`/overview` 只是把它们独立成页，不新增数据源 | 低 | 否（若认为算"新增"，可只保留 `/tasks` 顶部卡片并从导航移除总览） |
| 8 | 品牌 Logo / 主色最终确认 | 暂定 `#2563eb`（brand-600） | 低 | 否（改一行 `tailwind.config.js` 即可换色） |

---

## Part B · 任务拆解

### 10. 依赖包清单（Required Packages）

**新增 dependencies**
```
react-router-dom@^6.26.2       # 路由（createBrowserRouter / RouterProvider / NavLink）
```

**新增 devDependencies**
```
tailwindcss@^3.4.14            # 原子化 CSS + 设计令牌
postcss@^8.4.47                # Tailwind 依赖
autoprefixer@^10.4.20          # 浏览器前缀
@types/node@^22.7.5            # vite.config.ts 里用 path.resolve 时需要
```

**保持不变**
```
react@^18.3.1  react-dom@^18.3.1
@types/react@^18.3.18  @types/react-dom@^18.3.5
@vitejs/plugin-react@^4.3.4  typescript@^5.7.3  vite@^5.4.10
```

**不引入**：antd、MUI、clsx、tailwind-merge、lucide-react、zustand、redux、axios、react-query
（`cn()` 手写 8 行；图标内联 SVG；数据请求复用 `api.ts`）

安装命令：
```bash
npm i react-router-dom@^6.26.2
npm i -D tailwindcss@^3.4.14 postcss@^8.4.47 autoprefixer@^10.4.20 @types/node@^22.7.5
```

---

### 11. 有序任务列表（Task List）

> 共 **5 个任务**。T01 是所有任务的前置；T02 / T03 可并行；T04 依赖 T01–T03；T05 依赖全部。

---

#### **T01 · 工程基础设施与设计系统底座**　`P0`　依赖：无

**目标**：让 Tailwind 跑起来、别名可用、旧样式下线、常量与纯函数从巨石里剥离，且 `npm run dev` 能启动（此时页面可以是空壳）。

**源文件**
- ✏️ `package.json`（按 §10 加依赖）
- 🆕 `tailwind.config.js`（**完整照抄 §3 代码块**）
- 🆕 `postcss.config.js`
- ✏️ `vite.config.ts`（追加 `resolve.alias: { '@': path.resolve(__dirname,'src') }`，**proxy 段不动**）
- ✏️ `tsconfig.json`（追加 `baseUrl` + `paths`）
- ✏️ `index.html`（`<body class="bg-canvas text-ink-900 antialiased">`）
- 🆕 `src/index.css`（三指令 + base 层：`html,body,#root{min-height:100%}`、字体、`code/pre` 等宽字体栈、细滚动条、`::selection`）
- 🗑 `src/styles.css`
- ✏️ `src/main.tsx`（改引 `./index.css`）
- 🆕 `src/lib/cn.ts`、`src/lib/format.ts`、`src/lib/list.ts`、`src/lib/storage.ts`
- 🆕 `src/constants/options.ts`、`src/constants/nav.ts`

**验收**
1. `npm run dev` 无报错，页面背景为 `#f7f8fa`。
2. `import { cn } from '@/lib/cn'` 别名生效，`tsc --noEmit` 通过。
3. `src/constants/options.ts` 中 14 组常量与 `App.tsx` L43–L196 **逐字对齐**（含中文 label）。
4. `format.ts` 中 7 个函数与原实现**行为完全一致**（尤其 `friendlyError` 的 6 条映射、`pretty` 的 JSON 解析回退）。

---

#### **T02 · 全局状态与服务层**　`P0`　依赖：T01

**目标**：把 `App.tsx` 中所有 `fetch` 调用与全局状态抽离为可测试的模块，页面层不再直接接触 `apiFetch`。

**源文件**
- 🆕 `src/services/types.ts`、`taskService.ts`、`skillService.ts`、`fileService.ts`、`platformService.ts`
- 🆕 `src/context/ConsoleContext.tsx`、`ToastContext.tsx`、`ListViewContext.tsx`
- 🆕 `src/hooks/useListView.ts`、`useAsyncAction.ts`
- ⛔ `src/api.ts`（**禁止修改**）

**关键要求**
1. **接口平移必须逐条对照 §附录 A**，query 参数、header 组合、body 结构一字不差。
2. `ConsoleContext` 保持三个 `localStorage` key 原名，并保留三个 `useEffect` 的写回行为。
3. `refreshHealth()` 保留 `apiBase.replace(/\/api\/?$/,'')` 的 root 推导逻辑。
4. `ListViewContext` 初始值 = `createListViewState()`（5 个 key，`{search:'',page:1,pageSize:10}`）。
5. `useAsyncAction` 的 catch 分支统一 `notify(friendlyError(err),'err')`。

**验收**：所有 24 个接口在 services 中有一一对应的函数，且函数签名带完整 TS 类型（复用 `api.ts` 导出的类型）。

---

#### **T03 · UI 原语组件库**　`P0`　依赖：T01（**可与 T02 并行**）

**目标**：交付 25 个零业务耦合的浅色 SaaS 风组件，全部只用 §3 的令牌类名。

**源文件**：`src/components/ui/` 下全部 25 个文件（见 §2.6）

**关键要求**
1. **禁止硬编码颜色**（不许出现 `#xxxxxx` / `bg-blue-500`），一律走 `brand/ink/line/surface/success/...` 令牌。
2. `DataTable` 必须支持 `selectedKey`（对应原 `.selected-row`）与 `empty`（对应原 `.empty` 文案）。
3. `Modal`/`Drawer` 用 `createPortal` 挂到 `document.body`，支持 ESC 关闭 + 遮罩点击关闭 + 滚动锁定。
4. `useConfirm()` 返回 `Promise<boolean>`，用于替换 3 处 `window.confirm`。
5. `Toaster` 保留 **5000ms** 自动关闭；`ok` 用 `success` 令牌，`err` 用 `danger` 令牌。
6. 所有可聚焦元素统一 `focus:outline-none focus:shadow-focus`。

**验收**：建一个临时 `/__ui` 预览路由（合入前删除）逐个目视检查；`tsc --noEmit` 通过。

---

#### **T04 · 布局壳与路由**　`P0`　依赖：T01、T02、T03

**目标**：跑通「侧边栏 + 顶栏 + 路由」骨架，6 个页面用占位内容即可点通。

**源文件**
- 🆕 `src/router.tsx`
- ✏️ `src/App.tsx`（**1668 行 → Provider 组合 + RouterProvider，约 20 行**）
- 🆕 `src/layout/AppLayout.tsx`、`Sidebar.tsx`、`SidebarNavItem.tsx`、`Header.tsx`、`SettingsDialog.tsx`、`PageHeader.tsx`
- 🆕 `src/pages/NotFoundPage.tsx`、`OverviewPage.tsx`
- 🆕 6 个页面的**空壳文件**（`TasksPage/SkillsPage/FilesPage/ProvidersPage/SessionPage/ConfigPage`，仅 `<PageHeader/>` + TODO）

**关键要求**
1. 路由表严格按 §4.3；`/` → `Navigate to="/tasks"`。
2. `Header` 面包屑由 `nav.ts` + `useLocation()` 推导。
3. `SettingsDialog` 承接原 toolbar 的「接口地址 / 控制口令 / 保存设置」；租户下拉常驻 Header。
4. 「刷新当前页」：定义 `PageRefreshContext`（`register(fn)`），各 page 挂载时注册自己的 `reload`，Header 按钮调用之——等价原 `reloadCurrentTab()`。
5. 响应式：`<lg` 侧栏收为遮罩抽屉；`<md` 内容区 `p-4`。

**验收**：6 个导航项可点击切换，URL 变化，刷新浏览器停留在当前页，健康状态胶囊显示真实结果。

---

#### **T05 · 六大业务页面 + 业务组件 + 联调**　`P0`　依赖：T01、T02、T03、T04

**目标**：把 `App.tsx` 的 1668 行业务逻辑**无损**搬进 6 个页面 + 16 个业务组件，功能与原版逐项对齐。

**源文件**：`src/components/business/` 全部 16 个文件 + `src/pages/` 6 个页面的正式实现

**建议实施顺序（同一任务内的子步骤，逐步提交）**
| 步 | 内容 | 对照原代码行号 |
|---|---|---|
| S1 | `TasksPage` + `TaskStatusTag`/`TaskTable`/`TaskDetailPanel`（含 4 张 StatCard、状态筛选、搜索分页、查看/通过/驳回） | L1146–L1214 + L383–L404 + L528–L574 |
| S2 | `SessionPage` + `TaskDetailDrawer`（sessionId 查询、搜索分页、查看→抽屉） | L1602–L1633 + L576–L588 |
| S3 | `ProvidersPage` + `ProviderTable`/`ProviderForm`（preset 联动、密钥留空保持原值） | L1540–L1600 + L701–L714 + L1042–L1052 |
| S4 | `ConfigPage`（平台信息 8 项 + 外部系统卡片） | L1635–L1661 + L671–L678 |
| S5 | `FilesPage` + `FileUploader`/`FileTable`/`FileDetailPanel`/`SkillImportPanel`（拖拽上传、编辑、下载、删除、预览导入、勾选计数） | L1387–L1538 + L680–L699 + L823–L891 + L935–L1016 |
| S6 | `SkillsPage` + `SkillTable`/`SkillVersionTable`/`SkillForm`/`SkillResolvePanel`/`BindingForm`/`BindingTable`（**最复杂**：版本联动回填、删除级联 fallback、编辑滚动定位、能力匹配、业务绑定） | L1216–L1385 + L590–L657 + L716–L821 + L907–L933 + L1030–L1040 |

**⚠️ 高风险点（必须逐条核对）**
1. `refreshSkillVersions` 成功后会**反向回填 `skillForm`**（取 `current` 或 `data[0]`），且在空结果时清理 `selectedSkillKey` / `editingSkillVersion`（原 L610–L642）。
2. `deleteSkillVersion` 的三级 fallback：能力仍存在 → 刷该 key 版本；不存在 → 取第一个能力；一个都没有 → 清空并 `applySkillPreset(SKILL_PRESETS[0].value)`（原 L772–L806）。
3. `refreshTasks` 首次会自动 `loadTask(data[0].taskId)`（原 L538–L540）。
4. `refreshFiles` 会尽量保持当前选中文件，否则回落到 `data[0]`，并同步回填 `fileForm`（原 L680–L699）。
5. `skillImportSelection` 的默认勾选表达式 `selection[idx] ?? (item.valid && item.suggestedSelected)` 必须原样保留（原 L448、L979、L1506）。
6. `skillChoiceOptions` = `SKILL_PRESETS` + 后端 skills 去重合并（原 L373–L381）。
7. `saveSkill` body 需附 `publishedAt: null`（原 L724）。
8. `uploadSelectedFiles` 的 FormData 必须 append 空的 `description` / `tags`（原 L829–L830）。
9. 文件输入框上传后要 `e.currentTarget.value=''`（允许重复选同一文件，原 L1414）。
10. `downloadFile` 的 objectURL 创建/点击/revoke 全流程保留（原 L874–L891）。

**验收（功能零删减 Checklist）**
- [ ] 6 个页面全部可访问，数据正确渲染
- [ ] 6 处列表的搜索 + 每页条数(10/20/50/100) + 上/下页 + `x-y / total` 全部工作，且**跨页切换不丢失**
- [ ] 任务：状态筛选、刷新、查看详情、DONE 才显示通过/驳回、确认后列表与详情同步刷新
- [ ] 能力：列表 4 操作 / 版本历史 4 操作 / 编辑滚动定位 / 能力匹配 / 保存能力 / 保存绑定 / 当前接入表
- [ ] 文件：拖拽上传 + 选择文件（多选）/ 编辑保存 / 下载 / 删除 / 预览导入 / 勾选 / 导入选中 / 已选计数 / 清空预览
- [ ] 模型：列表 + preset 联动 + 密钥 + 3 个参数下拉 + 启用/当前 + 保存
- [ ] 会话：sessionId 查询 + 表格 + 查看抽屉
- [ ] 平台信息：8 项 + 外部系统提示
- [ ] 全局：Header 租户切换触发全页刷新、设置弹窗保存后生效、刷新按钮生效、健康状态、Toast（ok/err，5s）
- [ ] 所有删除操作走 `ConfirmDialog`（无 `window.confirm` 残留）
- [ ] `grep -r "styles.css"` 无残留；`grep -rn "#0a1220\|#4dd6c0"` 无残留
- [ ] `npm run build` 通过

---

### 12. 共享约定（Shared Knowledge —— 工程师必读）

```
【路径别名】
  一律使用 @/xxx 导入（@ → src），禁止 ../../../ 深层相对路径。

【接口契约】
  · 后端 REST 路径、query、header 组合一律照抄 §附录 A，禁止"顺手优化"。
  · 页面层禁止直接 import api.ts，必须经 services/*。
  · services 函数第一参数统一为 ctx: RequestCtx = { apiBase, token, tenantId }。

【错误处理】
  · 所有异步动作包在 useAsyncAction 内；catch 统一 notify(friendlyError(err), 'err')。
  · friendlyError 的 6 条中文映射（连接不到 / 口令不正确 / 口令不匹配 / 口令已存在 / 未找到 / 服务异常）原样保留。

【成功反馈】
  · 保留原有全部成功文案：已通过 / 已驳回 / 模型设置已保存 / 能力已保存 / 版本已切换 /
    能力已启用 / 能力已停用 / 能力版本已删除 / 绑定已保存 / 已上传 N 个文件 /
    文件已更新 / 文件已删除 / 已解析 N 个能力候选 / 已导入 N 个能力 / 正在编辑 x@v

【本地存储】
  · key 保持不变：ovanth-api-base / ovanth-console-token / ovanth-tenant-id

【样式纪律】
  · 禁止新建 .css 文件（除 src/index.css）；禁止内联 style（除动态宽高）。
  · 禁止硬编码颜色值与 Tailwind 默认调色板（bg-blue-500 ✗，bg-brand-600 ✓）。
  · 间距节奏：卡片间 gap-4/gap-5，卡片内 p-5，表单行 gap-3，页面 p-6。
  · 圆角：按钮/输入 rounded(8) · 卡片 rounded-lg(12) · 弹窗 rounded-xl(14) · 标签 rounded-full。

【组件纪律】
  · components/ui/* 不得 import services / context / constants（业务无关）。
  · components/business/* 不得发请求，只接收 props 与回调。
  · pages/* 负责数据编排与状态，是唯一调用 services 的层。

【文案语言】
  · 全部中文，沿用原 App.tsx 的"去技术化"表述（如 intent→场景、skill→能力、provider→模型、tenant→空间）。

【类型】
  · 业务数据类型一律从 @/api 导入，不得重复定义。
  · 表单值类型定义在对应 business 组件文件内并 export。
```

---

### 13. 任务依赖图

```mermaid
graph TD
    T01["T01 · 工程基础设施与设计系统底座<br/>tailwind/postcss/vite/tsconfig/index.css<br/>lib/* + constants/*"]
    T02["T02 · 全局状态与服务层<br/>services/* + context/* + hooks/*"]
    T03["T03 · UI 原语组件库<br/>components/ui/* (25)"]
    T04["T04 · 布局壳与路由<br/>router + App + layout/* + 页面空壳"]
    T05["T05 · 六大业务页面 + 业务组件 + 联调<br/>components/business/* (16) + pages/* (6)"]

    T01 --> T02
    T01 --> T03
    T01 --> T04
    T02 --> T04
    T03 --> T04
    T02 --> T05
    T03 --> T05
    T04 --> T05

    subgraph P["可并行"]
        T02
        T03
    end

    style T01 fill:#eff6ff,stroke:#2563eb,stroke-width:2px
    style T02 fill:#f0fdf4,stroke:#16a34a
    style T03 fill:#f0fdf4,stroke:#16a34a
    style T04 fill:#fffbeb,stroke:#d97706
    style T05 fill:#fef2f2,stroke:#dc2626,stroke-width:2px
```

**关键路径**：`T01 → (T02‖T03) → T04 → T05`
**工作量分布（估）**：T01 10% · T02 15% · T03 25% · T04 15% · T05 35%

---

*（完）*
