# 能力资产（能力中心 + 文件中心）重构设计

> 版本：v1.0（设计稿）
> 范围：`ovanth-service` 的 `skill` / `file` / `model` / `repository` / `api` 相关部分，以及 `ovanth-web` 控制台的对应适配
> 性质：**增量重构**。不引入微服务、消息总线、工作流引擎等重型组件，保持单体 + JdbcTemplate + Flyway 的既有技术选型
> 前提：Spring Boot 3.4.4 / Java 21 / PostgreSQL（生产）+ H2 MODE=PostgreSQL（本地）

---

## 1. 背景与目标

控制台侧「能力资产」下挂两个模块：**能力中心**（`/skills`）与**文件中心**（`/files`）。二者当前是两套独立演进的实现，缺少统一的资产抽象，且各自积累了结构性债务。本次重构目标：

| 目标 | 度量 |
|------|------|
| G1 统一能力资产抽象 | 能力中心与文件中心采用同一套分层规范；跨中心依赖收敛到唯一编排层 |
| G2 消除语义重载 | `is_default` 拆解为「当前版本」与「兜底绑定」两个正交概念，各自有唯一表达 |
| G3 存储可插拔 | 文件落地通过 `StorageProvider` SPI，本地实现为默认；DB 不再存绝对路径 |
| G4 数据一致性 | 写操作具备事务边界；文件不产生孤儿；导入具备溯源 |
| G5 API 面收敛 | 消灭 god controller 与两套 DTO；租户解析单一来源 |
| G6 类型语义诚实 | PROMPT/TOOL/FLOW 要么真正分流，要么显式标记降级，杜绝静默同链路 |

非目标（明确不做）：多租户物理隔离、能力市场/共享、Flow 编排引擎实现、对象存储实际接入（只留 SPI 位）、全链路审计日志。

---

## 2. 现状问题清单

### 2.1 已确认问题

| # | 问题 | 影响 |
|---|------|------|
| P1 | `skill_type` / `tool_policy` 为死配置，TOOL/FLOW 与 PROMPT 走同一 `chat` 链路 | 用户配置 TOOL 类型后行为与 PROMPT 完全一致，产品语义欺骗 |
| P2 | `is_default` 语义重载：既表示「该 key 的当前版本」，又被 `findDefaultSkill(tenant)` 当作「租户兜底能力」 | `findDefaultSkill` 按 `ORDER BY is_default DESC, id` 跨 skill_key 取首行，命中结果不可预测 |
| P3 | 文件中心三包分裂（`file`/`model`/`repository`）；`AiFileStorageService` 直接依赖 `java.nio.file`；DB 存绝对路径；`resolvePath` 无归属校验 | 无法换存储；换机器/换目录后全部文件失效；存在越权读取风险 |
| P4 | 导入无溯源（无 `source_file_id`）；`importSelected` 不检查 `valid`，可导入 `instruction` 为空的能力 | 无法回答「这个能力从哪来」；可产生空指令的废能力 |
| P5 | 事务缺失：`saveSkill` / `publishSkill` 多语句翻转 `is_default` 无事务；文件先写盘后写库 | 中断时出现「无当前版本」或「多当前版本」；写盘成功写库失败产生孤儿文件 |
| P6 | 表冗余：`ai_draft.biz` ≡ `application_id`、`flow_id` 零引用、`ai_file.uploaded_at` ≡ `created_at`、`original_name` ≡ `display_name`（代码写成同值） | 认知负担与误用风险 |
| P7 | `AiConsoleController` 541 行 / 9 依赖 / 7 领域；`/api/ai/skills` 与 `/api/console/skills` 两套手拼 `Map` DTO | 修改成本高，两套 DTO 易漂移 |
| P8 | 租户解析两套：`RequestScopeFilter`（`X-Tenant-Id` header）与 `@RequestParam tenantId` 覆盖 | 同一请求两个租户来源，越权面；前端 `api.ts` 实际只用 header，`?tenantId=` 是纯裸露风险 |

### 2.2 本次核实新增发现

| # | 问题 | 说明 |
|---|------|------|
| **P9** | **`ai_skill_binding` 的唯一约束对 `intent IS NULL` 的行完全失效** | `UNIQUE (tenant_id, application_id, intent, skill_key)` 中 `intent` 可为 NULL。SQL 标准下 NULL ≠ NULL，**PG 与 H2 均允许重复插入**（已在 H2 2.3.232 + `MODE=PostgreSQL` 实测确认：同一组 `intent IS NULL` 的行连插两次均成功，表内 2 行）。而 `SkillRepository.saveBinding` 用 `COALESCE(intent,'')` 判存在——**唯一性完全由应用层保证、DB 无兜底，且该「先查后写」本身存在并发竞态** |
| **P10** | **约束命名缺失导致迁移脚本已经踩过坑** | V4 创建匿名 `UNIQUE`，H2 命名为 `CONSTRAINT_INDEX_B`，V5 按 PG 名 drop 失败，被迫补 V7 收尾。后续任何「按名字 drop 约束」都不可靠 |
| **P11** | `SkillDefinition.enabled` 是版本行上的字段，与「能力整体是否可用」混淆 | `setSkillEnabled(key, version, false)` 停用的是单个版本，但控制台语义上用户想停的常是整个能力 |
| **P12** | `AiFileService.upload` 用 `file.getSize()` 写库，`AiFileStorageService.store` 用流实际落盘，二者无一致性校验，且无大小上限 | 可被用于磁盘打满；size 字段不可信 |
| **P13** | 无事务管理器显式配置且 `@Transactional` 只零星出现在 `SkillCatalogService` 的两个方法上 | `saveSkill` / `publishSkill` 这两个最需要事务的方法反而没有注解 |

> 结论：P9 + P10 意味着**不应继续在 `ai_skill_binding` 上做原地约束修补**，迁移策略必须绕开「按名 drop 约束」。见 §11。

---

## 3. 目标领域模型

### 3.1 统一抽象：能力资产（Capability Asset）

「能力资产」不是一个新实体，而是一个**视角**：租户在平台上沉淀的、可被 AI 任务复用的资产。它由两个**边界清晰、互不依赖**的子域构成：

```
                      ┌──────────────────────────────────────┐
                      │        能力资产（视角，非实体）        │
                      └──────────────────────────────────────┘
                                       │
              ┌────────────────────────┴────────────────────────┐
              │                                                 │
   ┌──────────▼───────────┐                        ┌────────────▼──────────┐
   │  能力中心 capability  │                        │     文件中心 file      │
   │  「可执行的知识」      │                        │   「可存取的字节流」    │
   ├──────────────────────┤                        ├───────────────────────┤
   │ Capability（主档）    │                        │ AssetFile（元数据）    │
   │ CapabilityVersion    │                        │ StorageProvider (SPI) │
   │ CapabilityBinding    │                        │ StoredObject          │
   │ CapabilityExecutor   │                        │                       │
   └──────────▲───────────┘                        └────────────▲──────────┘
              │                                                 │
              │            ┌────────────────────────┐           │
              └────────────┤  assetimport（编排层）  ├───────────┘
                           │  唯一允许同时依赖两者    │
                           │  FileToCapabilityImport │
                           └────────────────────────┘
```

### 3.2 边界划分：谁拥有什么

| 概念 | 归属 | 说明 |
|------|------|------|
| 能力主档 Capability | 能力中心 | `tenant + skill_key` 唯一。持有名称、类型、启用开关、**当前版本指针** |
| 能力版本 CapabilityVersion | 能力中心 | 不可变内容载体（instruction / tool_policy / flow_config）。持有溯源信息 |
| 能力绑定 CapabilityBinding | 能力中心 | `(application, intent) → skill_key` 的路由规则，含通配兜底 |
| 能力执行器 CapabilityExecutor | 能力中心 | 按 `CapabilityKind` 分流执行策略 |
| 文件元数据 AssetFile | 文件中心 | `tenant + file_id` 唯一。持有展示信息、存储引用、状态 |
| 存储对象 StoredObject | 文件中心 | `(storage_type, relative_path)` 二元组，是文件中心**唯一**对外暴露的存储坐标 |
| 文件 → 能力导入 | 编排层 `assetimport` | 读文件内容、解析、生成能力版本；**两个中心都不知道对方存在** |

### 3.3 依赖方向（硬约束）

```
api 层  ──▶ service 层 ──▶ repository 层 ──▶ JdbcTemplate
                │
                └──▶ domain（纯记录，无依赖）

capability ──✗──▶ file        （禁止）
file       ──✗──▶ capability  （禁止）
assetimport ──▶ capability.service（对外接口）
assetimport ──▶ file.service（对外接口）
agent      ──▶ capability.service + capability.exec
```

**溯源字段归属**：`source_file_id` 存在 `ai_skill_version` 上，而非建关联表。理由：
1. 「能力知道自己从哪来」是能力的固有属性，不是双向关系
2. 反查「某文件产出了哪些能力」用 `WHERE source_file_id = ?` 即可，无需关联表
3. **不建外键**（弱引用）：删文件不应连带删能力。查询侧 LEFT JOIN 不到时展示「源文件已删除」

---

## 4. 数据模型设计

### 4.1 目标表结构总览

| 表 | 变更类型 | 说明 |
|----|---------|------|
| `ai_skill` | **重建**（影子表换名） | 从「每版本一行」收敛为「每能力一行」的主档 |
| `ai_skill_version` | **新建** | 版本内容载体 + 溯源 |
| `ai_skill_binding` | **重建**（影子表换名） | 修复 P9 NULL 唯一性；`is_default` → `priority` |
| `ai_file` | **原地加列** | 加 `storage_type` / `relative_path` / `checksum_sha256` / `status` |
| `ai_draft` | 不动 | `skill_key`/`skill_version` 是执行快照非外键，保留；`biz`/`flow_id` 清理留待 V10 |

### 4.2 DDL 草案

> **PG/H2 兼容规约**（贯穿所有脚本，见 §11.1）：所有约束显式命名；不使用 `ON CONFLICT` / `DISTINCT ON` / 生成列 / `DO $$` / `CREATE INDEX CONCURRENTLY`；布尔用 `TRUE`/`FALSE`；时间统一 `TIMESTAMP WITH TIME ZONE`。

#### 4.2.1 `ai_skill`（能力主档）

```sql
CREATE TABLE IF NOT EXISTS ovanth.ai_skill_v2 (
    id                 BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    tenant_id          VARCHAR(128) NOT NULL DEFAULT 'default',
    skill_key          VARCHAR(128) NOT NULL,
    skill_name         VARCHAR(128) NOT NULL,
    skill_type         VARCHAR(32)  NOT NULL DEFAULT 'PROMPT',
    description        TEXT,
    enabled            BOOLEAN      NOT NULL DEFAULT TRUE,
    -- 当前生效版本指针。NULL = 该能力尚无已发布版本，resolve 时报错而非静默兜底
    current_version_id BIGINT,
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_ai_skill_tenant_key UNIQUE (tenant_id, skill_key),
    CONSTRAINT ck_ai_skill_type CHECK (skill_type IN ('PROMPT', 'TOOL', 'FLOW'))
);

CREATE INDEX IF NOT EXISTS idx_ai_skill_v2_tenant_enabled
    ON ovanth.ai_skill_v2 (tenant_id, enabled);
```

设计要点：
- `current_version_id` **不建外键**。与 `ai_skill_version.skill_id` 会形成循环引用，插入顺序难处理，收益不抵成本。改由服务层保证。
- `is_default` **彻底移除**。「当前版本」= `current_version_id`；「租户兜底」= 通配绑定（§4.2.3）。
- `enabled` 语义明确为**能力级开关**（P11）。版本级用 `ai_skill_version.status`。
- 发布操作从「N 行翻转」变为**单行 UPDATE**，事务需求大幅降低（P5 的根因消除）。

#### 4.2.2 `ai_skill_version`（能力版本）

```sql
CREATE TABLE IF NOT EXISTS ovanth.ai_skill_version (
    id             BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    tenant_id      VARCHAR(128) NOT NULL DEFAULT 'default',   -- 冗余，避免按租户查时 join
    skill_id       BIGINT       NOT NULL,
    version        VARCHAR(32)  NOT NULL,
    status         VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',      -- DRAFT / PUBLISHED / ARCHIVED
    instruction    TEXT,                                       -- PROMPT 必填
    tool_policy    TEXT,                                       -- TOOL 必填，JSON
    flow_config    TEXT,                                       -- FLOW 必填，JSON
    change_note    VARCHAR(512),
    source_type    VARCHAR(16)  NOT NULL DEFAULT 'MANUAL',     -- MANUAL / FILE_IMPORT / API
    source_file_id VARCHAR(64),                                -- 弱引用 ai_file.file_id，无 FK
    source_digest  VARCHAR(64),                                -- 导入时源内容 sha256，用于判断源文件是否已变更
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at   TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uk_ai_skill_version UNIQUE (skill_id, version),
    CONSTRAINT ck_ai_skill_version_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT ck_ai_skill_version_source CHECK (source_type IN ('MANUAL', 'FILE_IMPORT', 'API')),
    CONSTRAINT fk_ai_skill_version_skill FOREIGN KEY (skill_id)
        REFERENCES ovanth.ai_skill_v2 (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_ai_skill_version_skill_status
    ON ovanth.ai_skill_version (skill_id, status, published_at DESC);
CREATE INDEX IF NOT EXISTS idx_ai_skill_version_source_file
    ON ovanth.ai_skill_version (tenant_id, source_file_id);
```

设计要点：
- `ON DELETE CASCADE`：删能力自动清版本，避免悬挂（PG/H2 均支持）。
- 版本内容视为**准不可变**：`PUBLISHED` 后禁止修改 `instruction`/`tool_policy`/`flow_config`，只能新建版本或先 `ARCHIVED`。服务层强制，DB 不加触发器。
- `source_digest` 让控制台可以提示「源文件已更新，能力版本可能过期」，成本极低。

#### 4.2.3 `ai_skill_binding`（能力绑定）

```sql
CREATE TABLE IF NOT EXISTS ovanth.ai_skill_binding_v2 (
    id             BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    tenant_id      VARCHAR(128) NOT NULL DEFAULT 'default',
    -- '*' 表示通配全部应用（租户级兜底）
    application_id VARCHAR(128) NOT NULL,
    -- '' 表示通配全部意图。NOT NULL 修复 P9：PG 下 NULL 不参与唯一性比较
    intent         VARCHAR(128) NOT NULL DEFAULT '',
    skill_key      VARCHAR(128) NOT NULL,
    enabled        BOOLEAN      NOT NULL DEFAULT TRUE,
    -- 同层级多条绑定的择优顺序，越小越优先。替代语义重载的 is_default
    priority       INTEGER      NOT NULL DEFAULT 100,
    bind_config    TEXT,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_ai_skill_binding_v2 UNIQUE (tenant_id, application_id, intent, skill_key)
);

CREATE INDEX IF NOT EXISTS idx_ai_skill_binding_v2_lookup
    ON ovanth.ai_skill_binding_v2 (tenant_id, application_id, intent, enabled, priority);
```

设计要点：
- **`intent NOT NULL DEFAULT ''`** 是修复 P9 的关键。空串既能参与唯一约束，也能参与等值比较，PG/H2 行为一致。
- **通配 `application_id = '*'`** 承担原 `findDefaultSkill` 的兜底职责，且兜底目标是**明确指定的某个 skill_key**，不再跨 key 乱命中（修复 P2）。
- `skill_key` 不建外键：绑定可以先于能力创建（先声明路由后落能力），且删能力时保留绑定便于排查。服务层在 resolve 时报 `CapabilityNotFoundException`。

#### 4.2.4 `ai_file`（文件元数据，原地加列）

```sql
ALTER TABLE ovanth.ai_file ADD COLUMN IF NOT EXISTS storage_type     VARCHAR(32)  DEFAULT 'LOCAL';
ALTER TABLE ovanth.ai_file ADD COLUMN IF NOT EXISTS relative_path    VARCHAR(1024);
ALTER TABLE ovanth.ai_file ADD COLUMN IF NOT EXISTS checksum_sha256  VARCHAR(64);
ALTER TABLE ovanth.ai_file ADD COLUMN IF NOT EXISTS status           VARCHAR(16)  DEFAULT 'ACTIVE';

CREATE INDEX IF NOT EXISTS idx_ai_file_tenant_status
    ON ovanth.ai_file (tenant_id, status, created_at DESC);
```

字段语义：

| 字段 | 语义 | 备注 |
|------|------|------|
| `storage_type` | `LOCAL`（新，配合 `relative_path`）/ `LOCAL_ABS`（历史遗留，配合 `storage_path` 绝对路径） | 见 §11.3 的免配置迁移技巧 |
| `relative_path` | 相对存储根的路径，形如 `{tenant}/{yyyyMM}/{fileId}{ext}` | 换机器/换目录不失效（修复 P3） |
| `checksum_sha256` | 落盘时流式计算 | 校验 + 去重 + 导入溯源摘要（缓解 P12） |
| `status` | `PENDING` / `ACTIVE` / `DELETED` | 支撑两阶段落库，消除孤儿（修复 P5） |
| `original_name` | 上传时原始文件名，**不可变** | 语义与 `display_name` 明确分离（修复 P6） |
| `display_name` | 用户可编辑展示名，默认取 `original_name` | |
| `storage_path` | **废弃中**，仅 `LOCAL_ABS` 读取使用，V10 删除 | |
| `uploaded_at` | **废弃中**，停止写入，对外统一用 `created_at`，V10 删除 | |

---

## 5. 包结构与分层规范

### 5.1 统一分层

两个中心采用**完全相同**的五层结构，各自加一个特有子包：

```
api/         REST 入口，只做参数绑定 / 鉴权前置 / DTO 转换，不含业务分支
dto/         请求与响应记录（record），跨 console 与 ai 复用
domain/      纯数据记录 + 枚举，零框架依赖，可直接单测
repository/  JdbcTemplate 封装，只出 domain 对象，SQL 集中于此
service/     业务规则、校验、事务边界、编排
```

### 5.2 目标包树

```
com.ovanth.service
├── OvanthApplication.java
│
├── capability/                                  # 能力中心（原 skill 包）
│   ├── api/
│   │   ├── CapabilityConsoleController.java         /api/console/capabilities
│   │   ├── CapabilityBindingConsoleController.java  /api/console/capability-bindings
│   │   └── CapabilityQueryController.java           /api/ai/capabilities（只读，含 /resolve）
│   ├── dto/
│   │   ├── CapabilitySummary.java   CapabilityDetail.java
│   │   ├── CapabilityVersionSummary.java
│   │   ├── CapabilityUpsertRequest.java  CapabilityVersionUpsertRequest.java
│   │   ├── PublishRequest.java  BindingUpsertRequest.java  BindingSummary.java
│   │   └── ResolveResponse.java
│   ├── domain/
│   │   ├── Capability.java  CapabilityVersion.java  CapabilityBinding.java
│   │   ├── CapabilityKind.java（PROMPT/TOOL/FLOW）
│   │   ├── VersionStatus.java（DRAFT/PUBLISHED/ARCHIVED）
│   │   ├── VersionSource.java（MANUAL/FILE_IMPORT/API）
│   │   └── ResolvedCapability.java
│   ├── repository/
│   │   ├── CapabilityRepository.java
│   │   ├── CapabilityVersionRepository.java
│   │   └── CapabilityBindingRepository.java
│   ├── service/
│   │   ├── CapabilityCatalogService.java     # 查询
│   │   ├── CapabilityCommandService.java     # 写：创建/改版/发布/归档，事务边界在此
│   │   ├── CapabilityBindingService.java
│   │   ├── CapabilityResolveService.java     # 四级优先级解析链
│   │   └── CapabilityValidator.java          # 按 kind 差异化校验
│   └── exec/
│       ├── CapabilityExecutor.java（SPI）
│       ├── CapabilityExecutorRegistry.java
│       ├── PromptCapabilityExecutor.java
│       ├── ToolCapabilityExecutor.java
│       ├── FlowCapabilityExecutor.java
│       └── ExecutionPlan.java
│
├── file/                                        # 文件中心
│   ├── api/FileConsoleController.java               /api/console/files
│   ├── dto/  FileSummary.java  FileDetail.java  FileUpdateRequest.java
│   ├── domain/  AssetFile.java  FileStatus.java  StorageRef.java
│   ├── repository/AssetFileRepository.java
│   ├── service/
│   │   ├── AssetFileService.java        # 元数据 CRUD + 两阶段落库编排
│   │   └── FileContentService.java      # 读取内容（下载 / 文本解析入口）
│   └── storage/
│       ├── StorageProvider.java（SPI）
│       ├── StorageProviderRegistry.java
│       ├── StorageKey.java  StoredObject.java
│       ├── LocalStorageProvider.java    # storage_type = LOCAL / LOCAL_ABS
│       └── StorageProperties.java
│
├── assetimport/                                 # 跨中心编排（唯一双向依赖点）
│   ├── api/CapabilityImportController.java          /api/console/files/{fileId}/capability-*
│   ├── dto/  ImportPreviewResponse.java  ImportPreviewItem.java
│   │          ImportRequest.java  ImportItem.java  ImportResultResponse.java
│   └── service/
│       ├── FileToCapabilityImportService.java
│       └── CapabilityDocumentParser.java     # JSON 数组 / {skills:[]} / {items:[]} / 纯文本
│
├── platform/                                    # 原 config + service + security 归拢
│   ├── api/  PlatformConsoleController.java（/config /health）
│   │          ProviderConsoleController.java（/providers）
│   │          TaskConsoleController.java（/tasks /sessions）
│   ├── tenant/  TenantContext.java  TenantContextFilter.java
│   ├── security/ ConsoleTokenInterceptor.java  SecretProtector.java
│   ├── web/     GlobalExceptionHandler.java  WebMvcConfig.java  WebCorsConfig.java
│   └── config/  AiProperties  PlatformProperties  ToolGatewayProperties  OvanthConfig
│
├── agent/  llm/  tool/                          # 基本不动，仅接入点调整
└── model/  repository/                          # 收敛：AiFile/AiFileRepository 迁出，
                                                 # 仅保留 AiDraft* / AiTask* / ModelProvider*
```

### 5.3 分层硬规则

1. `api` 层禁止出现 `JdbcTemplate`、SQL 字符串、`java.nio.file`
2. `api` 层禁止返回 `Map<String, Object>`，必须返回 `dto` 包中的 record（消灭 P7 的手拼 Map）
3. `domain` 包禁止引入 Spring 注解，保证可脱离容器单测
4. `repository` 只接受与返回 `domain` 对象，不接受 DTO
5. `capability` 与 `file` 包之间**零 import**（可用 ArchUnit 或简单的 grep 检查兜底）
6. 事务注解**只加在 `service` 层的写方法**上

---

## 6. 存储抽象 SPI

### 6.1 接口定义

```java
package com.ovanth.service.file.storage;

/** 存储提供者 SPI。实现类通过 Spring Bean 注册，由 StorageProviderRegistry 按 type() 派发。 */
public interface StorageProvider {

    /** 存储类型标识，与 ai_file.storage_type 对应，例如 LOCAL / S3。 */
    String type();

    /** 写入内容并返回存储坐标。实现需流式计算 sha256 与实际字节数。 */
    StoredObject put(StorageKey key, InputStream in, String contentType) throws IOException;

    /** 打开读取流。实现必须校验 ref 归属，拒绝越界路径。 */
    InputStream open(StoredObject ref) throws IOException;

    /** 供 HTTP 下载使用的 Resource 视图。 */
    Resource asResource(StoredObject ref);

    /** 幂等删除。对象不存在时不得抛异常。 */
    void delete(StoredObject ref) throws IOException;

    boolean exists(StoredObject ref);
}

/** 写入请求坐标。relativePath 由 Provider 依据自身规则生成，调用方不指定物理路径。 */
public record StorageKey(String tenantId, String fileId, String originalName) {}

/** 存储坐标 + 落盘实测结果。文件中心对外只认这三元组，永不暴露绝对路径。 */
public record StoredObject(
        String storageType,
        String relativePath,
        long   sizeBytes,
        String checksumSha256) {}
```

### 6.2 本地实现要点

`LocalStorageProvider` 同时承担 `LOCAL` 与 `LOCAL_ABS` 两种类型：

```java
private Path resolveSafely(StoredObject ref) {
    Path base = switch (ref.storageType()) {
        case "LOCAL"     -> root;                       // 新数据：root + relativePath
        case "LOCAL_ABS" -> null;                       // 历史数据：relativePath 实为绝对路径
        default -> throw new IllegalArgumentException("unsupported storage type");
    };
    Path target = (base == null ? Path.of(ref.relativePath())
                                : base.resolve(ref.relativePath()))
                  .toAbsolutePath().normalize();
    // 归属校验：新数据强制落在 root 之下（修复 P3 的越界读取）
    if (base != null && !target.startsWith(root)) {
        throw new SecurityException("path escapes storage root");
    }
    return target;
}
```

路径生成规则（`LOCAL`）：`{safe(tenantId)}/{yyyyMM}/{fileId}{ext}`
- 用 `fileId` 而非原始文件名做主体，规避非法字符与重名
- 按月分目录，避免单目录文件数膨胀
- 原始文件名只存 DB（`original_name`），不进路径

配置项（新增到 `application.yml`）：

```yaml
platform:
  file-storage-dir: "${OVANTH_FILE_STORAGE_DIR:./data/files}"   # 已存在
  storage:
    type: "${OVANTH_STORAGE_TYPE:LOCAL}"                        # 默认写入使用的 provider
    max-file-size: "${OVANTH_MAX_FILE_SIZE:20MB}"               # 缓解 P12
    allowed-content-types: ""                                   # 空 = 不限制
```

### 6.3 归属与越权校验

除 Provider 内部的路径校验外，**服务层强制**：所有 `open/asResource/delete` 的入口都必须先经过 `AssetFileRepository.findByFileId(tenantId, fileId)`，即**先按租户查到元数据，再用元数据里的 `StorageRef` 去取内容**。禁止任何「由 HTTP 参数直接拼路径」的通路。这是防越权的第一道也是最重要的一道闸。

---

## 7. 能力解析与执行链路

### 7.1 解析优先级链（修复 P2）

输入：`tenantId`, `applicationId`, `intent`, `skillKey?`, `skillVersion?`

```
① skillKey 显式指定
   → 查主档 (tenant, skillKey)         ── 无 → CapabilityNotFoundException
   → enabled = false                    ──    → CapabilityDisabledException
   → skillVersion 指定 ? 查该版本(非 ARCHIVED)  ── 无 → VersionNotFoundException
                       : 取 current_version_id ── NULL → CapabilityNotPublishedException
   → 返回 ResolvedCapability(capability, version, binding = null)

② 未指定 skillKey → 走绑定链，取第一条命中的 enabled 绑定：
   L1  application_id = {app}  AND intent = {intent}    -- 精确
   L2  application_id = {app}  AND intent = ''          -- 应用级默认
   L3  application_id = '*'    AND intent = {intent}    -- 意图级跨应用
   L4  application_id = '*'    AND intent = ''          -- 租户兜底
   同层多条按 priority ASC, id ASC

③ 命中绑定 → 用 binding.skill_key 复用 ① 的 1.1~1.3 流程
④ 全部未命中 → 返回 null（AgentRunner 保持现有裸 prompt 行为，不报错）
```

单条 SQL 实现（标准 SQL，PG/H2 通吃）：

```sql
SELECT * FROM ovanth.ai_skill_binding_v2
 WHERE tenant_id = ?
   AND enabled = TRUE
   AND (application_id = ? OR application_id = '*')
   AND (intent = ?         OR intent = '')
 ORDER BY CASE WHEN application_id = ? THEN 0 ELSE 1 END,
          CASE WHEN intent = ?         THEN 0 ELSE 1 END,
          priority, id
 LIMIT 1
```

> 当 `intent` 入参为空时传 `''`，条件自然退化为 `intent = ''`，无需分支。

**`findDefaultSkill(tenantId)` 彻底删除。** 迁移脚本会为原先 `is_default = TRUE` 的能力自动生成一条 `('*', '')` 兜底绑定，保证线上行为兼容（见 §11.2）。

### 7.2 执行分流（修复 P1，保守方案）

采用**「类型语义诚实 + 显式降级」**策略，而非一次性实现三种执行引擎。

```java
public interface CapabilityExecutor {
    CapabilityKind kind();
    ExecutionPlan plan(ResolvedCapability capability, AiTaskRequest request);
}

/** 执行计划：告诉 AgentRunner 该怎么跑，以及是否发生了降级。 */
public record ExecutionPlan(
        String  systemPrompt,       // 注入的 system prompt
        List<String> declaredTools, // 声明可用的工具名（TOOL 类型解析自 tool_policy）
        boolean degraded,           // 是否降级执行
        String  degradeReason       // 降级原因码，随响应 metadata 返回
) {}
```

| Kind | 行为 | 降级标记 |
|------|------|---------|
| `PROMPT` | 与现状一致：`instruction` 拼入 system prompt | 无 |
| `TOOL` | 解析并校验 `tool_policy` 结构；将声明的工具清单以结构化文本注入 prompt；**实际工具调用仍走现有 `toolRequest` 通路，不自动编排** | `degraded=true`, `reason=TOOL_ORCHESTRATION_NOT_IMPLEMENTED` |
| `FLOW` | 默认**拒绝执行**，抛 `CapabilityNotExecutableException`；可通过配置放宽为按 PROMPT 降级 | `reason=FLOW_NOT_SUPPORTED` |

```yaml
ovanth:
  capability:
    flow-strategy: "${OVANTH_FLOW_STRATEGY:REJECT}"   # REJECT | DEGRADE_TO_PROMPT
```

降级信息随任务响应返回，控制台可见：

```json
{ "text": "...", "skillKey": "x", "skillVersion": "v2",
  "capability": { "kind": "TOOL", "degraded": true,
                  "degradeReason": "TOOL_ORCHESTRATION_NOT_IMPLEMENTED" } }
```

**这是本次设计对 P1 的核心回答**：不假装支持，也不推倒重来。用户配置 TOOL 时能力被真实解析与校验、工具清单真实注入、且被明确告知编排尚未实现。后续实现真正的 TOOL 编排时，只需替换 `ToolCapabilityExecutor` 的实现，接口与数据模型无需再改。

### 7.3 按类型差异化校验（修复 P4）

`CapabilityValidator` 在**保存版本**时执行：

| Kind | 必填 | 禁止 | 额外校验 |
|------|------|------|---------|
| PROMPT | `instruction` 非空白 | `tool_policy` / `flow_config` 必须为空 | `instruction` 长度 ≤ 32KB |
| TOOL | `tool_policy` 非空 | `flow_config` 必须为空 | 必须是合法 JSON 且含 `tools` 数组 |
| FLOW | `flow_config` 非空 | `tool_policy` 必须为空 | 必须是合法 JSON |

导入侧额外规则：`importSelected` **必须拒绝 `valid = false` 的条目**，不再静默跳过校验（当前实现只看 `selected`）。返回结果中对被拒条目给出 `status = "rejected"` 与原因。

---

## 8. API 层重构

### 8.1 Controller 拆分（修复 P7）

| 新 Controller | 路径前缀 | 依赖数 | 来源 |
|---------------|---------|-------|------|
| `CapabilityConsoleController` | `/api/console/capabilities` | 2 | 拆自 `AiConsoleController` |
| `CapabilityBindingConsoleController` | `/api/console/capability-bindings` | 1 | 同上 |
| `FileConsoleController` | `/api/console/files` | 2 | 同上 |
| `CapabilityImportController` | `/api/console/files/{fileId}/capability-preview` `/capability-import` | 1 | 同上 |
| `TaskConsoleController` | `/api/console/tasks`, `/api/console/sessions` | 1 | 同上 |
| `ProviderConsoleController` | `/api/console/providers` | 1 | 同上 |
| `PlatformConsoleController` | `/api/console/config`, `/health` | 4 | 同上 |
| `CapabilityQueryController` | `/api/ai/capabilities`（含 `/resolve`） | 1 | 重写自 `AiSkillController` |

**`AiConsoleController` 与 `AiSkillController` 删除。**

兼容策略：保留 `/api/console/skills*`、`/api/ai/skills*` 作为**一个发布周期的 `@Deprecated` 转发别名**（在新 Controller 上追加 `@RequestMapping` 数组即可，零额外代码），响应头加 `Deprecation: true`。前端切换完成后删除。

### 8.2 DTO 统一

新建 `capability/dto` 与 `file/dto`，一套 record 服务两个入口，差异只体现在 Summary / Detail 两个粒度：

```java
public record CapabilitySummary(
        String skillKey, String skillName, CapabilityKind skillType,
        String description, boolean enabled,
        String currentVersion, OffsetDateTime publishedAt, int versionCount) {}

public record CapabilityDetail(
        CapabilitySummary summary,
        CapabilityVersionSummary currentVersion,
        List<CapabilityVersionSummary> versions) {}

public record CapabilityVersionSummary(
        String version, VersionStatus status, boolean current,
        String instruction, String toolPolicy, String flowConfig,
        VersionSource sourceType, String sourceFileId, boolean sourceFileMissing,
        OffsetDateTime createdAt, OffsetDateTime publishedAt) {}
```

约定：**Summary 不含 `instruction`/`tool_policy` 等大字段，Detail 才含**。列表接口一律返回 Summary。

### 8.3 租户上下文统一（修复 P8）

```java
public final class TenantContext {
    private static final ThreadLocal<RequestScope> CURRENT = new ThreadLocal<>();

    public static RequestScope current() { ... }        // 缺省 default
    public static String currentTenant() { ... }
    public static void set(RequestScope scope) { ... }
    public static void clear() { ... }

    /** 供异步任务传播上下文，替代 AgentRunner 里手写的 set/clear。 */
    public static Runnable propagate(Runnable task) {
        RequestScope captured = current();
        return () -> { set(captured); try { task.run(); } finally { clear(); } };
    }
}
```

规则：

1. **唯一来源 = `X-Tenant-Id` 请求头**，由 `TenantContextFilter`（原 `RequestScopeFilter` 改名）解析
2. **删除所有 Controller 上的 `@RequestParam tenantId`**（前端 `api.ts` 已确认只用 header，无兼容负担）
3. Controller 通过 `TenantContext.currentTenant()` 取出，**显式作为参数传给 Service**——Service 保持无隐式上下文依赖，便于单测
4. Service 层**不再做 `scopeTenant()` 兜底**。「缺省为 default」只在 Filter 一处发生，杜绝隐式行为散落（当前 `SkillCatalogService`、`AiFileService`、`AiFileStorageService` 各有一份）
5. 异步链路统一用 `TenantContext.propagate(...)`

### 8.4 Console 鉴权前置

现状：每个方法首行 `if (!authorized(token)) return 403;`，共 20+ 处重复。

改为 `ConsoleTokenInterceptor`：

```java
@Configuration
class WebMvcConfig implements WebMvcConfigurer {
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(consoleTokenInterceptor)
                .addPathPatterns("/api/console/**");
    }
}
```

行为与现状一致：未配置 `platform.console-token` 时放行（保持本地单机可用性）。

### 8.5 全局异常处理

新增 `GlobalExceptionHandler`，统一错误响应格式：

```json
{ "error": "CAPABILITY_NOT_FOUND", "message": "capability not found: my_skill", "path": "/api/console/capabilities/my_skill" }
```

| 异常 | HTTP | error 码 |
|------|------|---------|
| `CapabilityNotFoundException` / `FileNotFoundException` | 404 | `*_NOT_FOUND` |
| `CapabilityDisabledException` / `CapabilityNotPublishedException` | 409 | `*_CONFLICT` |
| `CapabilityNotExecutableException` | 422 | `CAPABILITY_NOT_EXECUTABLE` |
| `IllegalArgumentException` | 400 | `BAD_REQUEST` |
| `SecurityException` | 403 | `FORBIDDEN` |
| 其他 | 500 | `INTERNAL_ERROR`（不回显堆栈） |

这也顺带修掉当前「`IllegalArgumentException` 直接冒泡成 500」的问题。

---

## 9. 事务与一致性策略（修复 P5、P12）

### 9.1 能力侧

| 操作 | 事务 | 说明 |
|------|------|------|
| 创建能力 + 首个版本 | `@Transactional` | 两表插入必须原子 |
| 保存新版本 | `@Transactional` | 单表，但含存在性校验 |
| **发布版本** | `@Transactional` | `UPDATE version SET status/published_at` + `UPDATE skill SET current_version_id` = **2 条 UPDATE**（旧实现是 N 行翻转） |
| 归档版本 | `@Transactional` | 若归档的是 current，自动切到 `published_at` 最新的其他 PUBLISHED 版本；无则置 NULL |
| 删除能力 | `@Transactional` | 版本由 FK CASCADE 清理 |
| 保存绑定 | `@Transactional` | upsert 单行 |

`current_version_id` 的引入让发布从「先全置 FALSE 再置一行 TRUE」（中间态：零个当前版本）变为「一行指针 UPDATE」（无中间态）。这是**结构性地消除**了 P5 的一半，而不只是加个注解。

### 9.2 文件侧：两阶段落库

上传（**先库后盘**，与现状相反）：

```
1. 生成 fileId
2. [TX] INSERT ai_file (status = 'PENDING', size_bytes = 0)       ── 提交
3. StorageProvider.put(...)  → StoredObject(实测 size + sha256)
4. [TX] UPDATE ai_file SET status='ACTIVE', size_bytes=?, checksum_sha256=?,
                            storage_type=?, relative_path=?                ── 提交
   失败 → 补偿：StorageProvider.delete(...) + DELETE ai_file 行
3 失败 → 补偿：DELETE ai_file 行
```

- 列表 / 详情 / 下载 / 导入**一律过滤 `status = 'ACTIVE'`**，PENDING 行对用户不可见
- 即使补偿也失败，残留的是一条 PENDING 行（不可见、无内容），而不是一个无人认领的磁盘文件——**故障形态从「不可回收的孤儿文件」降级为「可忽略的脏行」**
- `size_bytes` 与 `checksum_sha256` 均来自**落盘实测**，不再信任 `MultipartFile.getSize()`（修复 P12）
- 上传前按 `platform.storage.max-file-size` 校验

删除：

```
1. [TX] UPDATE ai_file SET status = 'DELETED'      ── 提交（用户视角已删除）
2. StorageProvider.delete(...)                      ── 幂等，失败仅告警
3. [TX] DELETE FROM ai_file WHERE ... AND status='DELETED'
```

第 2 步失败不阻塞业务；重复调用删除接口天然幂等。

### 9.3 导入侧

`FileToCapabilityImportService.importSelected` 整体 `@Transactional`：N 个能力要么全部导入成功，要么全部回滚。避免「导入 5 个成功 3 个」的半吊子状态。每个条目写入 `source_type='FILE_IMPORT'`、`source_file_id`、`source_digest`（修复 P4）。

---

## 10. 模型与调用流

### 10.1 类图

```mermaid
classDiagram
    direction LR

    %% ===== 能力中心 domain =====
    class Capability {
        +Long id
        +String tenantId
        +String skillKey
        +String skillName
        +CapabilityKind skillType
        +String description
        +boolean enabled
        +Long currentVersionId
        +OffsetDateTime createdAt
        +OffsetDateTime updatedAt
    }

    class CapabilityVersion {
        +Long id
        +String tenantId
        +Long skillId
        +String version
        +VersionStatus status
        +String instruction
        +String toolPolicy
        +String flowConfig
        +VersionSource sourceType
        +String sourceFileId
        +String sourceDigest
        +OffsetDateTime publishedAt
    }

    class CapabilityBinding {
        +Long id
        +String tenantId
        +String applicationId
        +String intent
        +String skillKey
        +boolean enabled
        +int priority
        +String bindConfig
    }

    class ResolvedCapability {
        +Capability capability
        +CapabilityVersion version
        +CapabilityBinding binding
        +CapabilityKind kind()
        +String skillKey()
        +String skillVersion()
    }

    class CapabilityKind {
        <<enumeration>>
        PROMPT
        TOOL
        FLOW
    }
    class VersionStatus {
        <<enumeration>>
        DRAFT
        PUBLISHED
        ARCHIVED
    }
    class VersionSource {
        <<enumeration>>
        MANUAL
        FILE_IMPORT
        API
    }

    %% ===== 能力中心 service / repository =====
    class CapabilityRepository {
        +Optional~Capability~ findByKey(String tenantId, String skillKey)
        +List~Capability~ listByTenant(String tenantId)
        +Long insert(String tenantId, Capability c)
        +void updateMeta(String tenantId, Capability c)
        +void updateCurrentVersion(String tenantId, String skillKey, Long versionId)
        +void deleteByKey(String tenantId, String skillKey)
    }

    class CapabilityVersionRepository {
        +Optional~CapabilityVersion~ findById(Long id)
        +Optional~CapabilityVersion~ findBySkillAndVersion(Long skillId, String version)
        +List~CapabilityVersion~ listBySkill(Long skillId)
        +List~CapabilityVersion~ listBySourceFile(String tenantId, String fileId)
        +Long insert(CapabilityVersion v)
        +void updateContent(CapabilityVersion v)
        +void updateStatus(Long id, VersionStatus status)
    }

    class CapabilityBindingRepository {
        +List~CapabilityBinding~ list(String tenantId, String applicationId)
        +Optional~CapabilityBinding~ resolveBest(String tenantId, String applicationId, String intent)
        +void upsert(String tenantId, CapabilityBinding b)
        +void delete(String tenantId, long id)
    }

    class CapabilityValidator {
        +void validateMeta(CapabilityUpsertRequest req)
        +void validateVersion(CapabilityKind kind, CapabilityVersion v)
    }

    class CapabilityCatalogService {
        +List~CapabilitySummary~ list(String tenantId)
        +CapabilityDetail detail(String tenantId, String skillKey)
        +List~CapabilityVersionSummary~ versions(String tenantId, String skillKey)
    }

    class CapabilityCommandService {
        +void createOrUpdate(String tenantId, CapabilityUpsertRequest req)
        +void saveVersion(String tenantId, String skillKey, CapabilityVersionUpsertRequest req)
        +void publish(String tenantId, String skillKey, String version)
        +void archive(String tenantId, String skillKey, String version)
        +void setEnabled(String tenantId, String skillKey, boolean enabled)
        +void delete(String tenantId, String skillKey)
    }

    class CapabilityResolveService {
        +ResolvedCapability resolve(String tenantId, AiTaskRequest request)
    }

    %% ===== 能力执行 =====
    class CapabilityExecutor {
        <<interface>>
        +CapabilityKind kind()
        +ExecutionPlan plan(ResolvedCapability c, AiTaskRequest req)
    }
    class PromptCapabilityExecutor
    class ToolCapabilityExecutor
    class FlowCapabilityExecutor
    class CapabilityExecutorRegistry {
        +CapabilityExecutor forKind(CapabilityKind kind)
    }
    class ExecutionPlan {
        +String systemPrompt
        +List~String~ declaredTools
        +boolean degraded
        +String degradeReason
    }

    %% ===== 文件中心 =====
    class AssetFile {
        +Long id
        +String tenantId
        +String fileId
        +String originalName
        +String displayName
        +String contentType
        +long sizeBytes
        +FileStatus status
        +StorageRef storageRef
        +String description
        +String tags
        +boolean enabled
        +OffsetDateTime createdAt
    }
    class StorageRef {
        +String storageType
        +String relativePath
        +String checksumSha256
    }
    class FileStatus {
        <<enumeration>>
        PENDING
        ACTIVE
        DELETED
    }

    class AssetFileRepository {
        +List~AssetFile~ listActive(String tenantId)
        +Optional~AssetFile~ findActive(String tenantId, String fileId)
        +void insertPending(String tenantId, AssetFile f)
        +void markActive(String tenantId, String fileId, StorageRef ref, long size)
        +void updateMeta(String tenantId, String fileId, FileUpdateRequest req)
        +void markDeleted(String tenantId, String fileId)
        +void purge(String tenantId, String fileId)
    }

    class StorageProvider {
        <<interface>>
        +String type()
        +StoredObject put(StorageKey key, InputStream in, String contentType)
        +InputStream open(StoredObject ref)
        +Resource asResource(StoredObject ref)
        +void delete(StoredObject ref)
        +boolean exists(StoredObject ref)
    }
    class LocalStorageProvider {
        -Path root
        -Path resolveSafely(StoredObject ref)
    }
    class StorageProviderRegistry {
        +StorageProvider forType(String storageType)
        +StorageProvider defaultProvider()
    }
    class StoredObject {
        +String storageType
        +String relativePath
        +long sizeBytes
        +String checksumSha256
    }
    class StorageKey {
        +String tenantId
        +String fileId
        +String originalName
    }

    class AssetFileService {
        +List~FileSummary~ list(String tenantId)
        +FileDetail detail(String tenantId, String fileId)
        +FileSummary upload(String tenantId, MultipartFile file, FileUpdateRequest meta)
        +void update(String tenantId, String fileId, FileUpdateRequest req)
        +void delete(String tenantId, String fileId)
    }
    class FileContentService {
        +Resource asDownload(String tenantId, String fileId)
        +String readText(String tenantId, String fileId)
        +String digest(String tenantId, String fileId)
    }

    %% ===== 编排层 =====
    class CapabilityDocumentParser {
        +List~ImportPreviewItem~ parse(String text, String fallbackName)
    }
    class FileToCapabilityImportService {
        +ImportPreviewResponse preview(String tenantId, String fileId)
        +ImportResultResponse importSelected(String tenantId, String fileId, ImportRequest req)
    }

    %% ===== 平台 =====
    class TenantContext {
        +RequestScope current()$
        +String currentTenant()$
        +Runnable propagate(Runnable task)$
    }
    class AgentRunner {
        +String submit(AiTaskRequest req)
        +String execute(AiTaskRequest req)
    }

    %% ===== 关系 =====
    Capability "1" *-- "0..*" CapabilityVersion : owns - FK cascade
    Capability --> CapabilityKind
    CapabilityVersion --> VersionStatus
    CapabilityVersion --> VersionSource
    Capability ..> CapabilityVersion : currentVersionId weak ptr
    CapabilityVersion ..> AssetFile : sourceFileId weak ref

    ResolvedCapability o-- Capability
    ResolvedCapability o-- CapabilityVersion
    ResolvedCapability o-- CapabilityBinding

    CapabilityCatalogService --> CapabilityRepository
    CapabilityCatalogService --> CapabilityVersionRepository
    CapabilityCommandService --> CapabilityRepository
    CapabilityCommandService --> CapabilityVersionRepository
    CapabilityCommandService --> CapabilityValidator
    CapabilityResolveService --> CapabilityRepository
    CapabilityResolveService --> CapabilityVersionRepository
    CapabilityResolveService --> CapabilityBindingRepository
    CapabilityResolveService ..> ResolvedCapability : creates

    CapabilityExecutor <|.. PromptCapabilityExecutor
    CapabilityExecutor <|.. ToolCapabilityExecutor
    CapabilityExecutor <|.. FlowCapabilityExecutor
    CapabilityExecutorRegistry o-- CapabilityExecutor
    CapabilityExecutor ..> ExecutionPlan : produces

    AgentRunner --> CapabilityResolveService
    AgentRunner --> CapabilityExecutorRegistry
    AgentRunner --> TenantContext

    AssetFile *-- StorageRef
    AssetFile --> FileStatus
    AssetFileService --> AssetFileRepository
    AssetFileService --> StorageProviderRegistry
    FileContentService --> AssetFileRepository
    FileContentService --> StorageProviderRegistry
    StorageProvider <|.. LocalStorageProvider
    StorageProviderRegistry o-- StorageProvider
    StorageProvider ..> StoredObject : returns
    StorageProvider ..> StorageKey : accepts

    FileToCapabilityImportService --> FileContentService
    FileToCapabilityImportService --> CapabilityCommandService
    FileToCapabilityImportService --> CapabilityDocumentParser
```

### 10.2 时序图

```mermaid
sequenceDiagram
    autonumber
    actor U as 控制台用户
    participant W as ovanth-web
    participant F as TenantContextFilter
    participant I as ConsoleTokenInterceptor
    participant FC as FileConsoleController
    participant AFS as AssetFileService
    participant AFR as AssetFileRepository
    participant SPR as StorageProviderRegistry
    participant LSP as LocalStorageProvider
    participant IC as CapabilityImportController
    participant IMP as FileToCapabilityImportService
    participant FCS as FileContentService
    participant PAR as CapabilityDocumentParser
    participant CCS as CapabilityCommandService
    participant CV as CapabilityValidator
    participant CR as CapabilityRepository
    participant CVR as CapabilityVersionRepository
    participant AR as AgentRunner
    participant CRS as CapabilityResolveService
    participant CBR as CapabilityBindingRepository
    participant REG as CapabilityExecutorRegistry
    participant EX as CapabilityExecutor
    participant MC as ModelClient

    rect rgb(238, 245, 255)
    Note over U,LSP: 阶段一 上传文件（两阶段落库，先库后盘）
    U->>W: 选择文件上传
    W->>F: POST /api/console/files (X-Tenant-Id, X-Console-Token)
    F->>F: TenantContext.set(RequestScope.from(header))
    F->>I: doFilter
    I->>I: 校验 console-token（未配置则放行）
    I->>FC: uploadFiles(files, meta)
    FC->>AFS: upload(tenantId, file, meta)
    AFS->>AFS: 校验大小 / contentType
    AFS->>AFR: [TX1] insertPending(fileId, status=PENDING)
    AFR-->>AFS: ok（已提交）
    AFS->>SPR: defaultProvider()
    SPR-->>AFS: LocalStorageProvider
    AFS->>LSP: put(StorageKey(tenant,fileId,name), stream, contentType)
    LSP->>LSP: 生成 {tenant}/{yyyyMM}/{fileId}{ext}，流式写盘并算 sha256
    LSP-->>AFS: StoredObject(LOCAL, relativePath, size, sha256)
    AFS->>AFR: [TX2] markActive(fileId, storageRef, size)
    AFR-->>AFS: ok（已提交）
    AFS-->>FC: FileSummary
    FC-->>W: 200 FileSummary[]
    Note right of AFS: 任一步失败 → 补偿 delete 盘 + purge 行<br/>最坏残留 PENDING 脏行（不可见），无孤儿文件
    end

    rect rgb(240, 250, 240)
    Note over U,CVR: 阶段二 从文件导入能力（带溯源，整体事务）
    U->>W: 点击「解析能力」
    W->>IC: GET /api/console/files/{fileId}/capability-preview
    IC->>IMP: preview(tenantId, fileId)
    IMP->>FCS: readText(tenantId, fileId)
    FCS->>AFR: findActive(tenantId, fileId)
    AFR-->>FCS: AssetFile(storageRef)
    FCS->>SPR: forType(storageRef.storageType)
    SPR-->>FCS: LocalStorageProvider
    FCS->>LSP: open(StoredObject)
    LSP->>LSP: resolveSafely：normalize + startsWith(root) 归属校验
    LSP-->>FCS: InputStream
    FCS-->>IMP: text + digest
    IMP->>PAR: parse(text, file.displayName)
    PAR-->>IMP: List<ImportPreviewItem>（含 valid / reason）
    IMP-->>IC: ImportPreviewResponse
    IC-->>W: 200 预览列表（无效项标红）

    U->>W: 勾选条目并确认导入
    W->>IC: POST /api/console/files/{fileId}/capability-import
    IC->>IMP: importSelected(tenantId, fileId, items)
    IMP->>IMP: [TX] 开启事务
    IMP->>IMP: 过滤 selected && valid（无效项直接 rejected，修复 P4）
    loop 每个有效条目
        IMP->>CCS: saveVersion(tenantId, skillKey, req{sourceType=FILE_IMPORT, sourceFileId, sourceDigest})
        CCS->>CV: validateVersion(kind, version)
        CV-->>CCS: ok / IllegalArgumentException
        CCS->>CR: findByKey(tenantId, skillKey)
        alt 能力不存在
            CCS->>CR: insert(Capability)
            CR-->>CCS: skillId
        end
        CCS->>CVR: insert(CapabilityVersion status=DRAFT)
        CVR-->>CCS: versionId
        opt 请求要求直接发布
            CCS->>CVR: updateStatus(versionId, PUBLISHED)
            CCS->>CR: updateCurrentVersion(skillKey, versionId)
        end
    end
    IMP->>IMP: [TX] 提交（任一失败则整体回滚）
    IMP-->>IC: ImportResultResponse(imported, rejected[])
    IC-->>W: 200
    end

    rect rgb(255, 248, 238)
    Note over AR,MC: 阶段三 任务执行（四级解析 + 类型分流 + 显式降级）
    AR->>CRS: resolve(tenantId, AiTaskRequest)
    alt 显式指定 skillKey
        CRS->>CR: findByKey(tenantId, skillKey)
        CR-->>CRS: Capability
    else 未指定 skillKey
        CRS->>CBR: resolveBest(tenantId, applicationId, intent)
        Note right of CBR: 单条 SQL 四级优先级<br/>(app,intent) > (app,'') > ('*',intent) > ('*','')<br/>同层按 priority, id
        CBR-->>CRS: CapabilityBinding 或 empty
        opt 无绑定命中
            CRS-->>AR: null（走裸 prompt，行为兼容）
        end
        CRS->>CR: findByKey(tenantId, binding.skillKey)
        CR-->>CRS: Capability
    end
    CRS->>CRS: 校验 enabled，否则 CapabilityDisabledException
    alt 请求指定了 version
        CRS->>CVR: findBySkillAndVersion(skillId, version)
    else 使用当前版本
        CRS->>CVR: findById(capability.currentVersionId)
        Note right of CVR: currentVersionId 为 NULL →<br/>CapabilityNotPublishedException（不再静默兜底）
    end
    CVR-->>CRS: CapabilityVersion
    CRS-->>AR: ResolvedCapability

    AR->>REG: forKind(resolved.kind())
    REG-->>AR: CapabilityExecutor
    AR->>EX: plan(resolved, request)
    alt kind = PROMPT
        EX-->>AR: ExecutionPlan(systemPrompt, degraded=false)
    else kind = TOOL
        EX->>EX: 解析校验 tool_policy，注入工具清单
        EX-->>AR: ExecutionPlan(degraded=true, TOOL_ORCHESTRATION_NOT_IMPLEMENTED)
    else kind = FLOW
        EX-->>AR: CapabilityNotExecutableException（默认 REJECT 策略）
    end
    AR->>MC: generate(plan.systemPrompt, userText)
    MC-->>AR: text
    AR-->>AR: 响应体附带 capability{kind, degraded, degradeReason}
    end
```

---

## 11. 迁移策略

### 11.1 PG / H2 兼容规约（所有脚本必须遵守）

> **本节及 §4.2 / §7.1 的全部 SQL 已在 H2 2.3.232 + `MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE`（与 `application.yml` 一致）下实测通过**，覆盖 20 项断言：
> 7 项 DDL（命名 UNIQUE / CHECK / 命名 FK ON DELETE CASCADE / `CREATE INDEX IF NOT EXISTS` / `CREATE TABLE AS SELECT` / `ADD COLUMN IF NOT EXISTS`）、
> 6 项回填（GROUP BY 收敛 / JOIN 回填 / 相关子查询 UPDATE / `ROW_NUMBER() OVER` / 两次 `ALTER TABLE RENAME TO`）、
> 5 项四级解析优先级、1 项空串 intent 唯一性拒绝、1 项 FK 级联删除。
> PG 侧因语法为标准子集，风险集中在 §14/U1 的数据前提而非语法。

| 规则 | 原因 |
|------|------|
| 所有约束显式命名 `CONSTRAINT xxx` | V4 匿名约束在 H2 叫 `CONSTRAINT_INDEX_B`，导致 V5 失败、V7 补救（P10） |
| **禁止**按名 `DROP CONSTRAINT` 修改历史匿名约束 | 同上。改用影子表方案 |
| 禁止 `ON CONFLICT` / `DISTINCT ON` / `DO $$` / 生成列 / `CREATE INDEX CONCURRENTLY` | PG 独有 |
| 允许 `ADD COLUMN IF NOT EXISTS` / `CREATE TABLE IF NOT EXISTS` / `CREATE INDEX IF NOT EXISTS` / `CREATE TABLE AS SELECT` / `ALTER TABLE RENAME TO` / `ROW_NUMBER()` | PG 与 H2(MODE=PostgreSQL) 均支持 |
| 布尔字面量用 `TRUE` / `FALSE`；时间统一 `TIMESTAMP WITH TIME ZONE` | 与既有脚本一致 |
| 新增列一律带 `DEFAULT` 且**先允许 NULL**，回填后再收紧 | 避免大表加 NOT NULL 锁表 |

### 11.2 三段式迁移

#### V8 — 结构增量（纯增，新旧代码均可运行）

```sql
-- 1. 备份（可回滚的兜底）
CREATE TABLE IF NOT EXISTS ovanth.ai_skill_v7_backup         AS SELECT * FROM ovanth.ai_skill;
CREATE TABLE IF NOT EXISTS ovanth.ai_skill_binding_v7_backup AS SELECT * FROM ovanth.ai_skill_binding;

-- 2. 新建目标表（影子表，见 §11.1 为何不原地改约束）
--    ai_skill_v2 / ai_skill_version / ai_skill_binding_v2 —— DDL 见 §4.2

-- 3. ai_file 原地加列 —— DDL 见 §4.2.4
```

#### V9 — 数据回填 + 换名（必须与新代码同批上线）

```sql
-- 3.1 能力主档：每个 (tenant, skill_key) 保留一行，元数据取"当前版本行"（is_default=TRUE 优先）
INSERT INTO ovanth.ai_skill_v2 (tenant_id, skill_key, skill_name, skill_type, description, enabled, created_at, updated_at)
SELECT s.tenant_id, s.skill_key, s.skill_name, s.skill_type, s.description,
       TRUE,                                  -- 能力级 enabled 默认开；原 enabled 是版本级语义
       MIN(s.created_at), MAX(s.updated_at)
  FROM ovanth.ai_skill s
 GROUP BY s.tenant_id, s.skill_key, s.skill_name, s.skill_type, s.description;
-- 注：若同 key 各版本的 name/type/description 不一致会产生多行，
--     回填后由 V9 末尾的校验 SQL 断言 (tenant_id, skill_key) 唯一；
--     实施时先跑一次 detect SQL 确认现网无此情况，有则人工归一。

-- 3.2 版本表：旧表每一行 → 一个版本
INSERT INTO ovanth.ai_skill_version
       (tenant_id, skill_id, version, status, instruction, tool_policy,
        source_type, created_at, updated_at, published_at)
SELECT s.tenant_id, n.id, s.version,
       CASE WHEN s.enabled = FALSE THEN 'ARCHIVED' ELSE 'PUBLISHED' END,
       s.instruction, s.tool_policy,
       'MANUAL', s.created_at, s.updated_at,
       COALESCE(s.published_at, s.updated_at)
  FROM ovanth.ai_skill s
  JOIN ovanth.ai_skill_v2 n
    ON n.tenant_id = s.tenant_id AND n.skill_key = s.skill_key;

-- 3.3 当前版本指针：原 is_default = TRUE 的版本即当前版本
UPDATE ovanth.ai_skill_v2 n
   SET current_version_id = (
       SELECT v.id FROM ovanth.ai_skill_version v
        WHERE v.skill_id = n.id
          AND v.version = (SELECT MAX(s.version) FROM ovanth.ai_skill s
                            WHERE s.tenant_id = n.tenant_id AND s.skill_key = n.skill_key
                              AND s.is_default = TRUE)
   );
-- 兜底：仍为 NULL 的，取 published_at 最新的 PUBLISHED 版本
UPDATE ovanth.ai_skill_v2 n
   SET current_version_id = (
       SELECT v.id FROM ovanth.ai_skill_version v
        WHERE v.skill_id = n.id AND v.status = 'PUBLISHED'
        ORDER BY v.published_at DESC, v.id DESC LIMIT 1)
 WHERE n.current_version_id IS NULL;

-- 3.4 绑定回填：NULL intent → ''，is_default → priority
INSERT INTO ovanth.ai_skill_binding_v2
       (tenant_id, application_id, intent, skill_key, enabled, priority, bind_config, created_at, updated_at)
SELECT b.tenant_id, b.application_id, COALESCE(b.intent, ''), b.skill_key, b.enabled,
       CASE WHEN b.is_default = TRUE THEN 10 ELSE 100 END,
       b.bind_config, b.created_at, b.updated_at
  FROM ovanth.ai_skill_binding b;

-- 3.5 【行为兼容关键】原 findDefaultSkill 的隐式租户兜底 → 显式通配绑定
--     为每个租户挑一个"原 is_default 命中概率最高"的能力，生成 ('*','') 兜底绑定
INSERT INTO ovanth.ai_skill_binding_v2 (tenant_id, application_id, intent, skill_key, enabled, priority)
SELECT t.tenant_id, '*', '', t.skill_key, TRUE, 900
  FROM (SELECT s.tenant_id, s.skill_key,
               ROW_NUMBER() OVER (PARTITION BY s.tenant_id
                                  ORDER BY s.is_default DESC, s.id) AS rn
          FROM ovanth.ai_skill s WHERE s.enabled = TRUE) t
 WHERE t.rn = 1
   AND NOT EXISTS (SELECT 1 FROM ovanth.ai_skill_binding_v2 b
                    WHERE b.tenant_id = t.tenant_id AND b.application_id = '*' AND b.intent = '');

-- 3.6 ai_file：历史绝对路径标记为 LOCAL_ABS，避免依赖迁移期未知的存储根配置
UPDATE ovanth.ai_file
   SET storage_type = 'LOCAL_ABS', relative_path = storage_path, status = 'ACTIVE'
 WHERE relative_path IS NULL;

-- 3.7 换名（旧表冻结为 legacy，不删）
ALTER TABLE ovanth.ai_skill           RENAME TO ai_skill_legacy;
ALTER TABLE ovanth.ai_skill_binding   RENAME TO ai_skill_binding_legacy;
ALTER TABLE ovanth.ai_skill_v2        RENAME TO ai_skill;
ALTER TABLE ovanth.ai_skill_binding_v2 RENAME TO ai_skill_binding;
```

> 换名后目标表沿用 `uk_ai_skill_tenant_key` / `idx_ai_skill_v2_*` 等**新名字**，与 legacy 表的旧索引名不冲突 —— 这正是采用影子表而非原地改约束的核心收益。

#### V10 — 清理（延后至少一个发布周期，确认线上稳定后）

```sql
ALTER TABLE ovanth.ai_file DROP COLUMN IF EXISTS storage_path;
ALTER TABLE ovanth.ai_file DROP COLUMN IF EXISTS uploaded_at;
ALTER TABLE ovanth.ai_draft DROP COLUMN IF EXISTS biz;       -- ≡ application_id
ALTER TABLE ovanth.ai_draft DROP COLUMN IF EXISTS flow_id;   -- 零引用
DROP TABLE IF EXISTS ovanth.ai_skill_legacy;
DROP TABLE IF EXISTS ovanth.ai_skill_binding_legacy;
DROP TABLE IF EXISTS ovanth.ai_skill_v7_backup;
DROP TABLE IF EXISTS ovanth.ai_skill_binding_v7_backup;
```

> `ai_draft.biz` 当前是 `NOT NULL` 且 `AiDraftRepository.create` 仍在写入。V10 之前需先改代码停写，再删列。

### 11.3 免配置的文件路径迁移技巧

存储根目录是**运行时配置**（`OVANTH_FILE_STORAGE_DIR`），SQL 迁移脚本无从得知。因此**不尝试在 SQL 里把绝对路径转成相对路径**，而是引入 `storage_type = 'LOCAL_ABS'` 这一过渡类型：

- 历史数据：`storage_type='LOCAL_ABS'`，`relative_path` = 原绝对路径，由 `LocalStorageProvider` 兼容读取（不做 root 归属校验，因为它本就在 root 外也可能成立）
- 新上传：一律 `storage_type='LOCAL'` + 相对路径 + 强制 root 归属校验
- 老文件随生命周期自然淘汰；如需彻底归一，后续可加一个控制台「存储路径归一」运维动作（**本次不做**）

零风险、零配置依赖、零停机。

### 11.4 回滚方案

| 阶段 | 回滚动作 |
|------|---------|
| V8 之后 | 无需回滚，纯增量，旧代码正常运行 |
| V9 之后（未上新代码） | 执行 `docs/design/rollback/V9_rollback.sql`：换名回退 + 从 `*_v7_backup` 恢复。**该脚本不进 Flyway**，人工执行 |
| V9 + 新代码上线后 | 回退代码版本 → 执行 V9 回滚脚本 → 重启。已产生的新数据（V9 后新增的能力版本）会丢失，需人工评估 |
| V10 之后 | **不可回滚**。故要求 V10 与 V9 至少间隔一个稳定发布周期 |

### 11.5 上线顺序

```
1. V8 上线（可独立发布，无代码变更）
2. 在预发用生产数据快照跑 V9，验证 §11.2 中 3.1 的唯一性断言
3. 新代码 + V9 同批发布
4. 观察 ≥1 个发布周期（关注：resolve 命中率、导入成功率、下载 404 率）
5. 前端切换完毕后删除 /api/*/skills 兼容别名
6. V10 上线
```

---

## 12. 任务分解

### 12.1 依赖图

```mermaid
graph TD
    T01["T01 基础设施与横切<br/>Flyway V8/V9 · 租户上下文 · 鉴权拦截器<br/>异常处理 · 事务开关"]
    T02["T02 文件中心重构<br/>StorageProvider SPI · 两阶段落库<br/>分层归位"]
    T03["T03 能力中心重构<br/>主档/版本模型 · 四级解析链<br/>类型校验 · 事务边界"]
    T04["T04 能力执行分流<br/>CapabilityExecutor SPI<br/>AgentRunner 接入 · 降级标记"]
    T05["T05 API 层重构与前端适配<br/>Controller 拆分 · DTO 统一<br/>导入编排 · ovanth-web"]

    T01 --> T02
    T01 --> T03
    T03 --> T04
    T02 --> T05
    T03 --> T05
    T04 --> T05

    style T01 fill:#e3f2fd,stroke:#1976d2
    style T02 fill:#e8f5e9,stroke:#388e3c
    style T03 fill:#e8f5e9,stroke:#388e3c
    style T04 fill:#fff3e0,stroke:#f57c00
    style T05 fill:#fce4ec,stroke:#c2185b
```

> T02 与 T03 完全独立，可并行。T04 体量最小，可与 T05 前半段重叠。

### 12.2 任务清单

---

#### T01 — 基础设施与横切关注点

**优先级** P0 | **依赖** 无 | **预估** 中

**涉及文件**

| 动作 | 文件 |
|------|------|
| 新建 | `resources/db/migration/V8__capability_asset_schema.sql` |
| 新建 | `resources/db/migration/V9__capability_asset_backfill.sql` |
| 新建 | `docs/design/rollback/V9_rollback.sql` |
| 新建 | `platform/tenant/TenantContext.java` |
| 改名 | `security/RequestScopeFilter.java` → `platform/tenant/TenantContextFilter.java` |
| 移动 | `security/RequestScope.java` → `platform/tenant/RequestScope.java` |
| 新建 | `platform/security/ConsoleTokenInterceptor.java` |
| 新建 | `platform/web/WebMvcConfig.java` |
| 新建 | `platform/web/GlobalExceptionHandler.java` |
| 新建 | `platform/web/ApiError.java` |
| 新建 | `capability/domain/exception/*`（4 个异常类） |
| 修改 | `config/PlatformProperties.java`（增 `storage.*` 配置） |
| 修改 | `resources/application.yml` |

**内容**
1. 编写 V8/V9 迁移脚本，严格遵守 §11.1 兼容规约
2. `TenantContext` 统一租户来源，提供 `propagate(Runnable)`
3. `ConsoleTokenInterceptor` 接管 `/api/console/**` 鉴权
4. `GlobalExceptionHandler` 统一错误响应
5. 确认 `DataSourceTransactionManager` 生效（`spring-boot-starter-jdbc` 自动配置已提供，验证即可）

**验收标准**
- [ ] H2 与 PostgreSQL 两套环境下 `mvn spring-boot:run` 均能完成 V1→V9 全量迁移，无报错
- [ ] 用生产数据快照跑 V9，执行断言 SQL `SELECT tenant_id, skill_key, COUNT(*) FROM ovanth.ai_skill GROUP BY 1,2 HAVING COUNT(*) > 1` 返回 0 行
- [ ] 断言 `SELECT COUNT(*) FROM ovanth.ai_skill WHERE current_version_id IS NULL` 的结果与迁移前「无 is_default 行的 skill_key 数」一致
- [ ] `V9_rollback.sql` 在快照上验证可完整回退
- [ ] 配置 `platform.console-token` 后，`/api/console/**` 无 token 返回 403；未配置时放行（行为与改造前一致）
- [ ] 任意 Controller 抛 `IllegalArgumentException` 时返回 400 + `{error, message, path}`，不再是 500

---

#### T02 — 文件中心重构

**优先级** P0 | **依赖** T01 | **预估** 中

**涉及文件**

| 动作 | 文件 |
|------|------|
| 新建 | `file/storage/StorageProvider.java` · `StorageKey.java` · `StoredObject.java` |
| 新建 | `file/storage/StorageProviderRegistry.java` · `LocalStorageProvider.java` |
| 新建 | `file/domain/AssetFile.java` · `FileStatus.java` · `StorageRef.java` |
| 新建 | `file/repository/AssetFileRepository.java` |
| 新建 | `file/service/AssetFileService.java` · `FileContentService.java` |
| 删除 | `file/AiFileStorageService.java` · `file/AiFileService.java` |
| 删除 | `model/AiFile.java` · `repository/AiFileRepository.java` |
| 新建 | `test/.../file/storage/LocalStorageProviderTest.java` |
| 新建 | `test/.../file/service/AssetFileServiceTest.java` |

**内容**
1. 定义并实现 `StorageProvider` SPI，`LocalStorageProvider` 支持 `LOCAL` + `LOCAL_ABS`
2. 路径归属校验：`normalize()` + `startsWith(root)`，越界抛 `SecurityException`
3. `AssetFileService` 实现两阶段落库（§9.2），落盘实测 size + sha256
4. 所有查询过滤 `status = 'ACTIVE'`
5. `FileContentService` 承担下载与文本读取，是**唯一**的内容出口

**验收标准**
- [ ] 上传后 DB 中 `storage_type='LOCAL'`、`relative_path` 形如 `{tenant}/{yyyyMM}/{fileId}.{ext}`，**不含绝对路径**
- [ ] `size_bytes` 与 `checksum_sha256` 与磁盘文件实测值一致（用 `shasum -a 256` 交叉验证）
- [ ] 构造写盘失败（如 root 目录只读），验证 DB 中不残留 ACTIVE 行且列表不可见
- [ ] 构造 `markActive` 失败，验证磁盘文件被补偿删除
- [ ] 单测：`relativePath` 传入 `../../etc/passwd` 时 `LocalStorageProvider.open` 抛 `SecurityException`
- [ ] 单测：用另一租户的 `tenantId` 查询他人 `fileId` 返回 empty，且不触碰磁盘
- [ ] 迁移后的历史文件（`LOCAL_ABS`）仍可正常下载
- [ ] 超过 `max-file-size` 的上传返回 400 且不落盘

---

#### T03 — 能力中心重构

**优先级** P0 | **依赖** T01 | **预估** 大

**涉及文件**

| 动作 | 文件 |
|------|------|
| 新建 | `capability/domain/Capability.java` · `CapabilityVersion.java` · `CapabilityBinding.java` |
| 新建 | `capability/domain/CapabilityKind.java` · `VersionStatus.java` · `VersionSource.java` · `ResolvedCapability.java` |
| 新建 | `capability/repository/CapabilityRepository.java` · `CapabilityVersionRepository.java` · `CapabilityBindingRepository.java` |
| 新建 | `capability/service/CapabilityCatalogService.java` · `CapabilityCommandService.java` · `CapabilityBindingService.java` · `CapabilityResolveService.java` · `CapabilityValidator.java` |
| 删除 | `skill/SkillCatalogService.java` · `SkillRepository.java` · `SkillDefinition.java` · `SkillBinding.java` · `ResolvedSkill.java` |
| 新建 | `test/.../capability/service/CapabilityResolveServiceTest.java` |
| 新建 | `test/.../capability/service/CapabilityCommandServiceTest.java` |

**内容**
1. 主档 / 版本 / 绑定三层 Repository，SQL 全部使用 §4.2 的新表
2. `CapabilityResolveService` 实现四级优先级链（§7.1），**删除 `findDefaultSkill`**
3. `CapabilityCommandService` 落实 §9.1 的事务边界；发布 = 2 条 UPDATE
4. `CapabilityValidator` 按 kind 差异化校验（§7.3）
5. 归档当前版本时的自动切换逻辑

**验收标准**
- [ ] 单测覆盖四级解析链全部分支：`(app,intent)` / `(app,'')` / `('*',intent)` / `('*','')` / 未命中返回 null / 显式 skillKey 短路
- [ ] 单测：`current_version_id IS NULL` 时 resolve 抛 `CapabilityNotPublishedException`（不再静默取任意版本）
- [ ] 单测：`enabled=false` 的能力 resolve 抛 `CapabilityDisabledException`
- [ ] 单测：不同 skill_key 之间**不会**互相命中（P2 回归测试）
- [ ] 单测：`intent=NULL` 与 `intent=''` 的绑定在 PG 与 H2 下均只能存在一条（P9 回归测试）
- [ ] 单测：PROMPT 类型传入非空 `tool_policy` 时保存被拒
- [ ] 单测：发布过程中人为抛异常，验证 `current_version_id` 与 version.status 一致回滚
- [ ] 归档当前版本后，`current_version_id` 自动指向 `published_at` 最新的其他 PUBLISHED 版本；无其他版本时置 NULL

---

#### T04 — 能力执行分流

**优先级** P1 | **依赖** T03 | **预估** 小

**涉及文件**

| 动作 | 文件 |
|------|------|
| 新建 | `capability/exec/CapabilityExecutor.java` · `ExecutionPlan.java` · `CapabilityExecutorRegistry.java` |
| 新建 | `capability/exec/PromptCapabilityExecutor.java` · `ToolCapabilityExecutor.java` · `FlowCapabilityExecutor.java` |
| 修改 | `agent/AgentRunner.java`（接入 Registry，改用 `TenantContext.propagate`） |
| 修改 | `config/AiProperties.java` 或新增 `CapabilityProperties.java`（`flow-strategy`） |
| 新建 | `test/.../capability/exec/CapabilityExecutorTest.java` |

**内容**
1. 三个 Executor 实现，`PromptCapabilityExecutor` 复刻现有 `buildSystemPrompt` 行为
2. `ToolCapabilityExecutor` 解析 `tool_policy` JSON、注入工具清单、标记降级
3. `FlowCapabilityExecutor` 按 `flow-strategy` 决定 REJECT 或降级
4. `AgentRunner` 响应体附加 `capability` 元信息块

**验收标准**
- [ ] PROMPT 能力的 system prompt 与重构前**逐字符一致**（回归保护）
- [ ] TOOL 能力执行后响应含 `capability.degraded=true` 与 `degradeReason=TOOL_ORCHESTRATION_NOT_IMPLEMENTED`
- [ ] TOOL 能力的 `tool_policy` 中声明的工具名出现在最终 system prompt 中
- [ ] `flow-strategy=REJECT`（默认）时 FLOW 能力返回 422 `CAPABILITY_NOT_EXECUTABLE`
- [ ] `flow-strategy=DEGRADE_TO_PROMPT` 时 FLOW 可执行且标记降级
- [ ] 异步 `submit` 路径下 `TenantContext` 正确传播（并发 2 个不同租户任务，验证互不串租）

---

#### T05 — API 层重构与前端适配

**优先级** P1 | **依赖** T02 + T03 + T04 | **预估** 大

**涉及文件**

| 动作 | 文件 |
|------|------|
| 新建 | `capability/api/CapabilityConsoleController.java` · `CapabilityBindingConsoleController.java` · `CapabilityQueryController.java` |
| 新建 | `capability/dto/*`（约 9 个 record） |
| 新建 | `file/api/FileConsoleController.java` · `file/dto/*`（3 个 record） |
| 新建 | `assetimport/api/CapabilityImportController.java` · `assetimport/dto/*`（5 个 record） |
| 新建 | `assetimport/service/FileToCapabilityImportService.java` · `CapabilityDocumentParser.java` |
| 新建 | `platform/api/TaskConsoleController.java` · `ProviderConsoleController.java` · `PlatformConsoleController.java` |
| 删除 | `api/AiConsoleController.java` · `api/AiSkillController.java` · `file/AiFileSkillImportService.java` |
| 修改 | `ovanth-web/src/api.ts` |
| 修改 | `ovanth-web/src/pages/SkillsPage.tsx` · `FilesPage.tsx` |
| 修改 | `ovanth-web/src/components/business/SkillForm.tsx` · `SkillTable.tsx` · `SkillVersionTable.tsx` · `SkillImportPanel.tsx` · `FileTable.tsx` · `FileDetailPanel.tsx` |

**内容**
1. 按 §8.1 拆分 8 个 Controller，每个依赖数 ≤ 4
2. 全量替换手拼 `Map<String,Object>` 为 dto record
3. 删除所有 `@RequestParam tenantId`，改用 `TenantContext.currentTenant()`
4. `FileToCapabilityImportService` 实现整体事务 + 溯源写入 + 拒绝 `valid=false`
5. 保留 `/api/console/skills*` 与 `/api/ai/skills*` 为 `@Deprecated` 别名
6. 前端：`SkillItem` 拆为 `CapabilitySummary` + `CapabilityVersionSummary`；能力页区分「能力级启停」与「版本级发布/归档」；文件页展示 `checksum` 与「已导出 N 个能力」；导入面板对 `valid=false` 项禁用勾选

**验收标准**
- [ ] 每个新 Controller 构造器依赖 ≤ 4 个，单文件 ≤ 200 行
- [ ] 全局搜索 `Map<String, Object>` 在 `api` 包中零命中
- [ ] 全局搜索 `@RequestParam` + `tenantId` 零命中
- [ ] 带 `?tenantId=other` 访问任意 console 接口，返回的仍是 `X-Tenant-Id` 头对应租户的数据（P8 回归测试）
- [ ] 控制台能力页、文件页、导入流程端到端可用，功能不回退
- [ ] 导入一个含 3 条记录（其中 1 条缺 `instruction`）的 JSON：预览标红 1 条且不可勾选；强行提交时返回 `rejected` 且**另外 2 条也不落库**（整体事务）
- [ ] 导入成功后，能力详情页显示来源文件名；删除源文件后显示「源文件已删除」而非报错
- [ ] `/api/ai/skills` 旧路径仍可访问且响应头含 `Deprecation: true`

---

## 13. 共享约定（Engineer 必读）

```
【命名】
- 数据库表/列：snake_case；Java：camelCase；REST 路径：kebab-case
- 领域语言统一用 capability（能力），DB 列名保留 skill_key/skill_type 不改（降低迁移风险）
  → 即：类名 Capability*，字段名 skillKey。这是刻意的不对称，勿"顺手统一"

【租户】
- 唯一来源：X-Tenant-Id 请求头 → TenantContextFilter → TenantContext
- 缺省为 "default" 的兜底只在 Filter 一处发生，Service 层不得再兜底
- Controller 取出后显式传参给 Service；Service 方法签名第一个参数恒为 String tenantId

【时间】
- 一律 OffsetDateTime + TIMESTAMP WITH TIME ZONE，DB 默认值用 CURRENT_TIMESTAMP
- 对外 JSON 序列化为 ISO-8601；空值输出 null 而非空串（当前代码输出 ""，本次统一为 null）

【错误】
- 响应体：{ "error": "SNAKE_UPPER_CODE", "message": "...", "path": "..." }
- 业务异常继承 RuntimeException，放在各中心的 domain/exception 包
- Repository 不抛业务异常，只返回 Optional / List

【事务】
- @Transactional 只加在 service 层写方法；readOnly 查询不加
- 跨中心编排（assetimport）的事务边界在编排 service 上，不在被调用的中心 service 上

【SQL】
- 全部集中在 repository；禁止在 service/api 出现 SQL 字符串
- 所有 SQL 必须 PG + H2 双兼容，参考 §11.1 规约
- 表名常量化：private static final String TABLE = "ovanth.xxx"

【DTO】
- 一律 record；列表接口返回 Summary（不含大字段），详情接口返回 Detail
- Console 与 /api/ai 共用同一套 dto，不再维护两份

【存储】
- 任何代码不得直接使用 java.nio.file 操作文件，一律经 StorageProvider
- 取内容前必须先按 (tenantId, fileId) 查到元数据，禁止由 HTTP 参数拼路径

【测试】
- 当前项目仅有 1 个单测，本次每个任务的验收标准中标注的用例为最低要求
- Repository 层测试用 H2 + @JdbcTest；Service 层用 Mockito
```

---

## 14. 尚不明确 / 需要确认

| # | 事项 | 当前假设 | 影响 |
|---|------|---------|------|
| U1 | 现网 `ai_skill` 中是否存在同 `skill_key` 但 `skill_name`/`skill_type`/`description` 不一致的多版本行 | 假设不存在。V9 的 3.1 用 GROUP BY 全字段回填，若存在会产出多行并触发唯一约束失败 | **上线前必须跑 detect SQL 确认**，有则人工归一。这是 V9 唯一的硬风险点 |
| U2 | 是否有除 ovanth-web 外的调用方在用 `/api/ai/skills` 或 `?tenantId=` | 假设仅 `ovanth-client` 与控制台。`ovanth-client` 仅含 3 个类且不涉及 skill 接口 | 若有外部调用方，兼容别名需保留更久 |
| U3 | `ai_draft.biz` 的 `NOT NULL` 约束 | V10 删列前需先改 `AiDraftRepository.create` 停写 | 需在 T05 或独立小任务中处理，本设计未纳入 5 个任务（避免超出任务数上限），建议并入 T01 |
| U4 | TOOL 类型的真实编排何时实现 | 本次仅做 SPI + 降级标记 | 若产品要求本期即可用，T04 需扩为完整实现，工作量翻倍 |
| U5 | 是否需要「文件内容变更后提示能力过期」的 UI | 已预留 `source_digest` 字段，但 T05 未安排 UI | 字段成本为零，UI 可后续增量 |
| U6 | 存储根目录在生产的实际配置值 | 影响 `LOCAL_ABS` 历史文件能否读到 | 迁移后需人工抽查若干历史文件的下载 |

---

*文档结束。类图与时序图已同步导出至 `docs/design/capability-asset-class-diagram.mermaid` 与 `docs/design/capability-asset-sequence-diagram.mermaid`。*
