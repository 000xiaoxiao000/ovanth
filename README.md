# Ovanth

> 一个**不包含领域业务代码**的通用 AI 基础平台。平台负责模型访问、Provider 配置、通用能力（Capability）调用、运行记录、会话聚合、工具网关、连接器与业务技能；前端控制台与业务应用分别独立维护，业务应用自己负责 Prompt、输入数据、输出 Schema 和最终业务写回。

![Ovanth 系统架构](docs/images/ovanth-architecture.svg)

## 设计边界

```text
业务应用
  -> ovanth-client / HTTP API
  -> tenant + user scope
  -> application / capability / session
  -> model provider or tool gateway
  -> run record
```

平台**不定义**订单、客户、审批、库存等领域对象，也**不实现**领域写回逻辑。`applicationId`、`intent`、`context` 都是调用方提供的通用标识和 JSON 数据。

## 模块组成

```mermaid
graph TD
  Biz["业务应用<br/>(ourAccurateTest 等)"] -->|submit / execute / confirm| Client["ovanth-client<br/>薄 HTTP 客户端 SDK"]
  Client -->|HTTP /api/ai/*| Svc["ovanth-service<br/>端口 8898"]
  Web["ovanth-web<br/>React 控制台 5173"] -->|/api/console/*| Svc
  Svc -->|LangChain4j| LLM["LLM 服务商<br/>DeepSeek / OpenAI"]
  Svc -->|ToolGateway| Tools["业务工具 / 连接器<br/>Git·Jira·Tapd·Coverage"]
  Svc --> PG[("PostgreSQL<br/>ovanth schema")]
```

| 模块 | 技术 | 产物 | 职责 |
| --- | --- | --- | --- |
| `ovanth-service` | Spring Boot 3.4.4 · LangChain4j 1.12.2 · Flyway 10 | `jar` | AI 草稿编排核心服务（运行时、能力引擎、Provider 路由、连接器、工具网关、文件存储） |
| `ovanth-client` | Spring Web · Jackson | `jar`（Maven 依赖） | 业务侧薄客户端 SDK，提交任务 / 轮询草稿 / 确认写回 / 调用连接器 |
| `ovanth-web` | React 18 · Vite 5 · Tailwind · react-router | `dist`（静态站点） | 平台管理控制台（任务、技能、Provider、应用、文件、配置） |

> 各模块独立 README：
> - [ovanth-service 模块说明](ovanth-service/README.md)
> - [ovanth-client 模块说明](ovanth-client/README.md)
> - [ovanth-web 模块说明](ovanth-web/README.md)

## 核心交互：一次 AI 任务的生命周期

```mermaid
sequenceDiagram
  participant Biz as 业务应用
  participant Client as ovanth-client
  participant Svc as ovanth-service
  participant Model as LLM 服务商
  participant DB as PostgreSQL

  Biz->>Client: submit(applicationId, intent, context)
  Client->>Svc: POST /api/ai/tasks
  Svc->>Svc: 解析 Capability / 选择 Executor
  Svc->>Model: 调用 Provider（ModelRouter 分级）
  Model-->>Svc: 生成草稿
  Svc->>DB: 保存 RunRecord + Draft + Session
  Svc-->>Client: {taskId}
  Client-->>Biz: AiTaskSubmissionResponse

  Biz->>Client: getDraft(taskId) 轮询
  Client-->>Biz: 草稿内容（confirmed=false）

  Note over Biz: human-in-the-loop 审核
  Biz->>Client: confirm(taskId, true)
  Client->>Svc: POST /api/ai/tasks/{id}/confirm
  Svc-->>Biz: 业务侧按草稿写回
```

## 通用能力

| 能力 | 说明 |
| --- | --- |
| `chat` / `model.generate` | 使用调用方提供的 system/user/input 调用当前作用域 Provider |
| `tool.call` | 通过工具网关调用相对路径工具 |
| `echo` | 连通性和集成测试能力 |
| `skill` | 可复用业务能力包，支持版本、发布和按应用绑定 |
| 异步运行 | 创建运行记录，后台执行并保存状态、输入、输出和错误 |
| 会话 | 按 `sessionId` 聚合运行记录 |
| Provider | 租户级 OpenAI-compatible Provider，密钥后端 AES-GCM 加密保存 |

## 配置分层

`application.yml` 只保留启动和基础设施配置，以及没有数据库配置时的默认 Provider。管理台保存的租户 Provider 优先级更高。

必须使用环境变量或密钥系统管理：

- `OVANTH_DB_URL`
- `OVANTH_DB_USERNAME`
- `OVANTH_DB_PASSWORD`
- `OVANTH_ENCRYPTION_KEY`
- `OVANTH_API_KEY`（仅作为启动兜底）

可选安全配置：

- `OVANTH_CONSOLE_TOKEN`：设置后控制台请求必须携带相同的 `X-Console-Token`；未设置时控制台接口默认开放，便于本地和内网独立部署。

数据库用户需要先在 PostgreSQL 中创建，并使用与启动环境一致的密码。密码不再提供默认值，避免应用使用错误密码连接数据库：

```sql
CREATE USER ovanth WITH PASSWORD 'replace-with-a-strong-password';
CREATE DATABASE ovanth OWNER ovanth;
```

如果用户或数据库已经存在，可执行：

```sql
ALTER ROLE ovanth WITH PASSWORD 'replace-with-a-strong-password';
GRANT ALL PRIVILEGES ON DATABASE ovanth TO ovanth;
```

也可以使用项目提供的初始化脚本（需要本机已安装 `psql` 和 `createdb`，并且当前 PostgreSQL 管理员允许密码登录）：

```bash
export OVANTH_DB_PASSWORD='replace-with-a-strong-password'
export PGPASSWORD='postgres-admin-password'
./scripts/init-postgresql.sh
```

启动前设置数据库连接信息（`SPRING_DATASOURCE_*` 也支持，但 `OVANTH_DB_*` 优先）：

```bash
export OVANTH_DB_URL='jdbc:postgresql://127.0.0.1:5432/ovanth'
export OVANTH_DB_USERNAME='ovanth'
export OVANTH_DB_PASSWORD='replace-with-a-strong-password'
```

生产环境中，认证网关应注入 `X-Tenant-Id` 和 `X-User-Id`。平台当前按这些请求头建立作用域，不把它们当作独立认证机制。

## HTTP API

异步运行：

```http
POST /api/ai/tasks
X-Tenant-Id: tenant-a
X-User-Id: user-1
Content-Type: application/json

{
  "applicationId": "generic-chat",
  "intent": "chat",
  "sessionId": "session-1",
  "context": {
    "system": "You are a concise assistant.",
    "user": "Hello"
  }
}
```

同步运行使用 `POST /api/ai/execute`，运行记录和会话查询仍使用 `/api/ai/tasks` 相关接口。

前后端分离：

- 后端服务：`ovanth-service`，默认端口 `8898`
- 前端控制台：`ovanth-web`，默认端口 `5173`
- 设置 `OVANTH_CONSOLE_TOKEN` 后，控制台请求使用 `X-Console-Token` 校验；Provider 密钥永不返回前端
- 未设置 `OVANTH_CONSOLE_TOKEN` 时，控制台接口不做口令校验
- 前端通过 Vite 代理连接后端（`/api`、`/actuator` → `8898`）

技能相关接口：

- `GET /api/ai/skills` / `GET /api/ai/skills/{skillKey}` / `GET /api/ai/skills/{skillKey}/versions`
- `GET /api/ai/skills/resolve`
- `GET/POST /api/console/skills` / `POST /api/console/skills/{skillKey}/publish`
- `GET/POST /api/console/skill-bindings`

客户端 SDK 支持 `submit(..., skillKey, skillVersion, context)`、`execute(..., skillKey, skillVersion, context)` 和技能查询接口。

## 构建与启动

项目要求 Java 21：

```bash
export JAVA_HOME=/Library/Java/JavaVirtualMachines/openjdk-21.jdk/Contents/Home
export OVANTH_ENCRYPTION_KEY='a-long-random-secret'
mvn clean install
java -jar ovanth-service/target/ovanth-service-0.1.0-SNAPSHOT.jar
```

如需为控制台启用口令校验，再额外设置：

```bash
export OVANTH_CONSOLE_TOKEN='change-me'
```

PostgreSQL 使用独立的 `ovanth` schema，Flyway 迁移位于 `ovanth-service/src/main/resources/db/migration/`（V1~V15，覆盖 ai_draft、ai_session、platform_configuration、ai_skill / 版本化、ai_file、capability_asset、connector_config、application_registry、token_usage、access_mode 与 savings 等主题）。

前端控制台：

```bash
cd ovanth-web
npm install
npm run dev
```

构建产物：`ovanth-web/dist/`，预览 `npm run preview`。
