# ovanth-service

`ovanth-service` 是 Ovanth 平台的**后端主服务**，基于 Spring Boot 3.4.4 构建，默认端口 `8898`，使用独立的 `ovanth` PostgreSQL schema（Flyway 管理）。它承载运行时、能力（Capability）/技能（Skill）引擎、Provider 与模型路由、连接器网关、工具网关、文件与资产存储，是平台唯一有状态的核心。

## 包结构

```mermaid
graph TD
  API["api / platform.api<br/>REST 控制器"] --> SVC["service / capability / connector / file"]
  SVC --> DOM["domain / model<br/>领域模型与实体"]
  SVC --> REPO[("repository<br/>JPA / JDBC")]
  SVC --> EXT["llm / tool / connector.adapter<br/>外部集成"]
  EXT --> LLM["LangChain4j + 模型"]
  EXT --> TG["ToolGatewayClient"]
  EXT --> CONN["ConnectorAdapter<br/>Git/Jira/Tapd/Zentao/Coverage"]
  REPO --> PG[("PostgreSQL · ovanth")]
```

| 包 | 职责 |
| --- | --- |
| `api` / `platform.api` | REST 控制器：AI 执行、任务、应用注册/握手、平台/技能控制台、连接器、文件、资产导入 |
| `capability` | 能力主档、版本、绑定、解析、三种 Executor（Prompt / Tool / Flow）、目录与命令服务 |
| `connector` | 连接器配置、调用、适配器（Git / Jira / Tapd / Zentao / Coverage）、注册表 |
| `file` | 资产文件领域、存储抽象（`StorageProvider` / `LocalStorageProvider`）、控制台接口 |
| `model` | `AiDraft` / `AiTaskRequest` / `AiTaskResponse` / `ModelProvider` / `ApplicationRegistry` 等实体 |
| `llm` | `ModelRouter` 分级路由、`ModelClient` / `LangChainModelClient`、响应缓存、上下文裁剪、优雅降级 |
| `platform` | 租户作用域（`TenantContext` / `RequestScope` / `TenantContextFilter`）、安全（`ConsoleTokenInterceptor` / `SecretProtector`）、Web 异常处理 |
| `security` | 密钥 AES-GCM 加密（`SecretProtector`）、Token 哈希 |
| `service` | 应用准入（`ApplicationAccessService` / `QuotaService`）、Provider 服务、Agent（`AgentHandler` / `AgentRunner`） |
| `assetimport` | 从文件批量解析并导入能力（Capability）文档 |

## 关键流程

### 能力解析与执行

```mermaid
flowchart LR
  A[请求到达] --> B{Capability 解析}
  B -->|命中 skillKey/intent| C[ResolvedCapability]
  C --> D{Executor 类型}
  D -->|Prompt| E[PromptCapabilityExecutor]
  D -->|Tool| F["ToolCapabilityExecutor → ToolGateway"]
  D -->|Flow| G[FlowCapabilityExecutor]
  E --> H["ModelRouter → Provider"]
  F --> H
  G --> H
  H --> I[保存 AiDraft + RunRecord]
```

### Provider 与模型分级路由

`ModelRouter` 按 `platform.model-router.intent-tiers` 将不同复杂度任务路由到不同档位（cheap / standard / premium），复用默认 Provider 凭证但替换模型名；命中 `premium-keywords` 时升档。响应缓存与上下文裁剪在调用前后介入，零 token 命中缓存直接返回。

## REST API

### 业务调用面（`/api/ai`）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/ai/tasks` | 异步提交 AI 任务，返回 `taskId` |
| GET | `/api/ai/tasks/{taskId}` | 查询任务（状态 / 上下文 / 结果 / 错误） |
| GET | `/api/ai/tasks/{taskId}/draft` | 获取草稿 |
| POST | `/api/ai/tasks/{taskId}/confirm` | 确认 / 驳回草稿（human-in-the-loop） |
| GET | `/api/ai/tasks/sessions/{sessionId}/tasks` | 按会话聚合任务 |
| POST | `/api/ai/execute` | 同步执行并返回结果 |
| GET | `/api/ai/config` | 平台配置探针 |
| POST | `/api/ai/register` | 业务线注册，签发应用令牌（明文仅返回一次） |
| GET | `/api/ai/handshake` | 接入自检（registered / active / tokenValid / allowed） |
| GET | `/api/ai/capabilities` · `/api/ai/skills` | 能力列表 |
| GET | `/api/ai/capabilities/{skillKey}` · `/skills/{skillKey}` | 能力详情 |
| GET | `/api/ai/capabilities/{skillKey}/versions` | 能力版本列表 |
| GET | `/api/ai/skills/resolve` | 按 applicationId + intent 解析能力 |

### 控制台面（`/api/console`，受 `X-Console-Token` 保护）

| 域 | 主要端点 |
| --- | --- |
| Tasks | `GET /api/console/tasks` · `GET /api/console/tasks/{id}` · `POST /api/console/tasks/{id}/confirm` · `POST /api/console/tasks/confirm-batch-by-status` · `GET /api/console/sessions/{sid}/tasks` |
| Capabilities | `GET/POST /api/console/capabilities` · `GET /api/console/capabilities/{skillKey}` · `POST /api/console/capabilities/{skillKey}/versions` · `POST .../publish` · `POST .../archive` · `PUT .../enabled` · `DELETE .../{skillKey}` |
| Skill bindings | `GET/POST /api/console/capability-bindings` · `DELETE /api/console/capability-bindings/{id}` |
| Providers | `GET/POST /api/console/providers` · `GET /api/console/providers/{name}/secret`（仅保存后回显） |
| Applications | `GET/POST /api/console/applications` · `GET /api/console/applications/savings` · `POST /api/console/applications/{id}/deactivate|revoke-token|rotate-token` |
| Connectors | `GET/POST /api/console/connectors` · `GET /api/console/connectors/{id}` · `PUT/DELETE` · `GET .../{id}/invocations` |
| Files | `GET/POST /api/console/files` · `GET/PUT/DELETE /api/console/files/{fileId}` · `GET .../{fileId}/download` |
| Asset import | `GET /api/console/files/{fileId}/capability-preview` · `POST /api/console/files/{fileId}/capability-import` |
| Platform | `GET /api/console/config` · `GET /health` |

### 连接器调用面

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/connectors/invoke` | 按 `connectorId` + 同步范围拉取外部数据（JIRA / 禅道 / TAPD / Git / 覆盖率） |

## 配置

主配置：`src/main/resources/application.yml`。

```yaml
server:
  port: 8898

ai:
  api-key: "${OVANTH_API_KEY:}"
  base-url: "${OVANTH_BASE_URL:https://api.deepseek.com/v1}"
  model: "${OVANTH_MODEL:deepseek-chat}"
  max-tokens: "${OVANTH_MAX_TOKENS:8192}"
  temperature: "${OVANTH_TEMPERATURE:0.7}"

platform:
  console-token: "${OVANTH_CONSOLE_TOKEN:}"
  encryption-key: "${OVANTH_ENCRYPTION_KEY:}"
  access-mode: "${OVANTH_ACCESS_MODE:STRICT}"   # STRICT | SANDBOX | PERMISSIVE
  model-router:
    enabled: "${OVANTH_MODEL_ROUTER_ENABLED:true}"
    intent-tiers:
      chat: cheap
      requirement.parse: cheap
      coverage.analyze: standard
      git.analyze: standard
  response-cache:
    enabled: "${OVANTH_CACHE_ENABLED:true}"
    ttl-seconds: 3600
  quota:
    enabled: "${OVANTH_QUOTA_ENABLED:true}"
    daily-tokens-per-app: 200000
  storage:
    type: "${OVANTH_STORAGE_TYPE:LOCAL}"
    max-file-size: "${OVANTH_MAX_FILE_SIZE:20MB}"

tool-gateway:
  base-url: "${AI_TOOL_GATEWAY_BASE_URL:http://localhost:8899}"
  tool-token: "${AI_TOOL_GATEWAY_TOKEN:local-ai-tool-token}"
```

核心环境变量：

| 变量 | 说明 |
| --- | --- |
| `OVANTH_DB_URL` / `OVANTH_DB_USERNAME` / `OVANTH_DB_PASSWORD` | 数据库连接（优先级高于 `SPRING_DATASOURCE_*`） |
| `OVANTH_ENCRYPTION_KEY` | Provider 密钥 AES-GCM 加密密钥（必填） |
| `OVANTH_API_KEY` | 兜底默认 Provider 密钥 |
| `OVANTH_CONSOLE_TOKEN` | 控制台口令；未设置则控制台接口开放 |
| `OVANTH_ACCESS_MODE` | 未注册业务线准入策略 `STRICT` / `SANDBOX` / `PERMISSIVE` |
| `AI_TOOL_GATEWAY_BASE_URL` / `AI_TOOL_GATEWAY_TOKEN` | 业务工具网关地址与令牌 |

## 数据库迁移

`src/main/resources/db/migration/`（Flyway，schema `ovanth`）：

```text
V1  ai_draft                 V9  capability_asset_backfill
V2  ai_session               V10 connector_config
V3  platform_configuration   V11 application_registry
V4  ai_skill                 V12 application_model_access
V5  ai_skill_versioning      V13 application_registry_token
V6  ai_file                  V14 token_usage
V7  fix_ai_skill_legacy…     V15 access_mode_and_savings
V8  capability_asset_schema
```

## 构建与启动

```bash
# 在项目根构建全部模块
mvn clean install

# 直接运行
export OVANTH_ENCRYPTION_KEY='a-long-random-secret'
export OVANTH_DB_URL='jdbc:postgresql://127.0.0.1:5432/ovanth'
export OVANTH_DB_USERNAME='ovanth'
export OVANTH_DB_PASSWORD='replace-with-a-strong-password'
java -jar ovanth-service/target/ovanth-service-0.1.0-SNAPSHOT.jar
```

健康检查：`GET /health`（Actuator `health,info`）。
