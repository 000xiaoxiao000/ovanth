# AI Platform

一个不包含领域业务代码的通用 AI 基础平台。平台负责模型访问、Provider 配置、通用能力调用、运行记录、会话聚合、工具网关和业务技能；前端控制台单独工程维护，业务应用负责自己的 Prompt、输入数据、输出 Schema 和最终业务写回。

## 设计边界

```text
业务应用
  -> ai-platform-client / HTTP API
  -> tenant + user scope
  -> application / capability / session
  -> model provider or tool gateway
  -> run record
```

平台不定义订单、客户、审批、库存等领域对象，也不实现领域写回逻辑。`applicationId`、`intent`、`context` 都是调用方提供的通用标识和 JSON 数据。

## 通用能力

| 能力 | 说明 |
| --- | --- |
| `chat` | 使用调用方提供的 system/user/input 调用当前作用域 Provider |
| `model.generate` | `chat` 的兼容别名 |
| `tool.call` | 通过工具网关调用相对路径工具 |
| `echo` | 连通性和集成测试能力 |
| `skill` | 可复用业务能力包，支持版本、发布和按应用绑定 |
| 异步运行 | 创建运行记录，后台执行并保存状态、输入、输出和错误 |
| 会话 | 按 `sessionId` 聚合运行记录 |
| Provider | 租户级 OpenAI-compatible Provider，密钥后端 AES-GCM 加密保存 |

## 配置分层

`application.yml` 只保留启动和基础设施配置，以及没有数据库配置时的默认 Provider。管理台保存的租户 Provider 优先级更高。

必须使用环境变量或密钥系统管理：

- `AI_PLATFORM_DB_URL`
- `AI_PLATFORM_DB_USERNAME`
- `AI_PLATFORM_DB_PASSWORD`
- `AI_PLATFORM_ENCRYPTION_KEY`
- `AI_PLATFORM_API_KEY`（仅作为启动兜底）

可选安全配置：

- `AI_PLATFORM_CONSOLE_TOKEN`：设置后控制台请求必须携带相同的 `X-Console-Token`；未设置时控制台接口默认开放，便于本地和内网独立部署。

数据库用户需要先在 PostgreSQL 中创建，并使用与启动环境一致的密码。密码不再提供默认值，避免应用使用错误密码连接数据库：

```sql
CREATE USER ai_platform WITH PASSWORD 'replace-with-a-strong-password';
CREATE DATABASE ai_platform OWNER ai_platform;
```

如果用户或数据库已经存在，可执行：

```sql
ALTER ROLE ai_platform WITH PASSWORD 'replace-with-a-strong-password';
GRANT ALL PRIVILEGES ON DATABASE ai_platform TO ai_platform;
```

也可以使用项目提供的初始化脚本（需要本机已安装 `psql` 和 `createdb`，并且当前 PostgreSQL 管理员允许密码登录）：

```bash
export AI_PLATFORM_DB_PASSWORD='replace-with-a-strong-password'
export PGPASSWORD='postgres-admin-password'
./scripts/init-postgresql.sh
```

启动前设置数据库连接信息（`SPRING_DATASOURCE_*` 也支持，但 `AI_PLATFORM_DB_*` 优先）：

```bash
export AI_PLATFORM_DB_URL='jdbc:postgresql://127.0.0.1:5432/ai_platform'
export AI_PLATFORM_DB_USERNAME='ai_platform'
export AI_PLATFORM_DB_PASSWORD='replace-with-a-strong-password'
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

- 后端服务：`ai-platform-service`，默认端口 `8898`
- 前端控制台：`ai-platform-web`，默认端口 `5173`
- 设置 `AI_PLATFORM_CONSOLE_TOKEN` 后，控制台请求使用 `X-Console-Token` 校验；Provider 密钥永不返回前端
- 未设置 `AI_PLATFORM_CONSOLE_TOKEN` 时，控制台接口不做口令校验
- 前端通过 `VITE_API_BASE_URL` 连接后端，开发时也可以直接用 Vite 代理

技能相关接口：

- `GET /api/ai/skills`
- `GET /api/ai/skills/{skillKey}`
- `GET /api/ai/skills/{skillKey}/versions`
- `GET /api/ai/skills/resolve`
- `GET /api/console/skills`
- `POST /api/console/skills`
- `GET /api/console/skills/{skillKey}/versions`
- `POST /api/console/skills/{skillKey}/publish`
- `GET /api/console/skill-bindings`
- `POST /api/console/skill-bindings`

客户端 SDK 支持 `submit(..., skillKey, skillVersion, context)`、`execute(..., skillKey, skillVersion, context)` 和技能查询接口。

前端控制台：

```bash
cd ai-platform-web
npm install
npm run dev
```

## 构建与启动

项目要求 Java 21：

```bash
export JAVA_HOME=/Library/Java/JavaVirtualMachines/openjdk-21.jdk/Contents/Home
export AI_PLATFORM_ENCRYPTION_KEY='a-long-random-secret'
mvn clean install
java -jar ai-platform-service/target/ai-platform-service-0.1.0-SNAPSHOT.jar
```

如需为控制台启用口令校验，再额外设置：

```bash
export AI_PLATFORM_CONSOLE_TOKEN='change-me'
```

PostgreSQL 使用独立的 `ai_platform` schema，Flyway 迁移位于 `ai-platform-service/src/main/resources/db/migration/`。
