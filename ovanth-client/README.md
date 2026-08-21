# ovanth-client

`ovanth-client` 是供**业务应用**接入 Ovanth 平台的薄 HTTP 客户端 SDK。它只依赖 Spring Web / Context、Jackson 与 Slf4j，职责单一：提交 AI 任务、轮询草稿、确认写回、查询技能，以及调用连接器拉取外部平台数据。所有敏感凭证（Provider 密钥、外部平台 token）都**只存在于 Ovanth 控制台**，SDK 永不传输 `token / email / apiPassword` 等字段。

## 依赖与坐标

```xml
<dependency>
  <groupId>com.ovanth</groupId>
  <artifactId>ovanth-client</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

## 配置

`OvanthProperties`（前缀 `ovanth`）：

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `ovanth.base-url` | `http://localhost:8898` | Ovanth 服务地址 |
| `ovanth.connect-timeout-ms` | `2000` | 连接超时 |
| `ovanth.read-timeout-ms` | `120000` | 读取超时 |
| `ovanth.tenant-id` | `default` | 租户作用域，映射为 `X-Tenant-Id` |
| `ovanth.user-id` | — | 用户作用域，映射为 `X-User-Id` |
| `ovanth.tool-token` | — | 工具网关 / 控制台临时令牌 |
| `ovanth.application-token` | — | 注册后由平台签发的应用令牌（`X-Application-Token`） |

```yaml
ovanth:
  base-url: http://localhost:8898
  tenant-id: oAT
  application-token: ${OVANTH_APP_TOKEN:}
```

`OvanthClientConfig` 通过 `@EnableConfigurationProperties(OvanthProperties.class)` 启用；若业务应用未扫描 `com.ovanth.client` 包，请在启动类上 `@Import(OvanthClientConfig.class)` 或显式扫描该包。

## 主要组件

```mermaid
graph TD
  Biz[业务应用] --> DC[OvanthDraftClient]
  Biz --> CC[OvanthConnectorClient]
  DC -->|/api/ai/*| Svc[(ovanth-service)]
  CC -->|/api/connectors/invoke| Svc
  DC -->|register/handshake| Svc
```

| 类 | 职责 |
| --- | --- |
| `OvanthDraftClient` | 任务提交/查询、草稿轮询、确认、技能查询、注册与握手自检 |
| `OvanthConnectorClient` | 调用连接器拉取外部数据（JIRA / 禅道 / TAPD / Git / 覆盖率） |
| `OvanthProperties` | 连接配置（`@ConfigurationProperties`） |
| `OvanthClientConfig` | 启用配置属性，纳入 Spring 容器 |

## 最小接入示例

```java
@RestController
public class MyAiController {

    private final OvanthDraftClient ovanth;

    public MyAiController(OvanthDraftClient ovanth) {
        this.ovanth = ovanth;
    }

    @PostMapping("/analyze")
    public String analyze() {
        // 1) 提交异步任务
        var submitted = ovanth.submit(
            "my-app",                     // applicationId
            "requirement.parse",          // intent
            "session-1",                  // sessionId
            Map.of("requirement", "用户登录后展示仪表盘")
        );
        String taskId = submitted.taskId();

        // 2) 轮询草稿（业务侧自行决定重试/超时策略）
        JsonNode draft = ovanth.getDraft(taskId);

        // 3) human-in-the-loop：确认后由业务侧写回
        ovanth.confirm(taskId, true);
        return draft.toString();
    }
}
```

### 注册与自检

```java
public class RegisterAndSelfCheckSample {
    void demo(OvanthDraftClient ovanth) {
        // 首次接入：注册并保存返回的令牌，后续调用自动携带
        var reg = ovanth.register("my-app", "My App", "team-a", "需求解析");
        ovanth.setApplicationToken(reg.token());

        // 启动自检：是否已关联平台、是否被准入、可用哪些模型
        var hs = ovanth.handshake("my-app");
        // hs.registered() / hs.active() / hs.tokenValid() / hs.allowed()

        // 探活
        boolean up = ovanth.ping();
    }
}
```

### 技能解析与连接器

```java
public class SkillAndConnectorSample {
    void demo(OvanthDraftClient ovanth, OvanthConnectorClient connector,
              Object context, Object rangeJson) {
        // 解析当前应用下某意图对应的技能
        JsonNode resolved = ovanth.resolveSkill("my-app", "requirement.parse", null, null);

        // 通过 SDK 提交带技能版本的任务
        ovanth.submit("my-app", "skill.run", "session-1", "req-parser", "v3", context);

        // 拉取外部平台数据（凭证由平台保管，业务只传同步范围）
        JsonNode data = connector.invoke("jira-req", rangeJson, "release/1.2", 200);
    }
}
```

## 关键方法速查

| 方法 | 对应端点 | 返回 |
| --- | --- | --- |
| `submit(appId, intent, sessionId, skillKey, skillVersion, context)` | `POST /api/ai/tasks` | `AiTaskSubmissionResponse` |
| `execute(appId, intent, skillKey, skillVersion, context)` | `POST /api/ai/execute` | `JsonNode`（同步结果） |
| `getTask(taskId)` | `GET /api/ai/tasks/{taskId}` | `AiTaskRecord` |
| `getDraft(taskId)` | `GET /api/ai/tasks/{taskId}/draft` | `JsonNode` |
| `confirm(taskId, confirmed)` | `POST /api/ai/tasks/{taskId}/confirm` | `void` |
| `listSkills()` / `getSkill(key)` / `listSkillVersions(key)` | `/api/ai/skills/*` | `JsonNode` |
| `resolveSkill(appId, intent, key, ver)` | `GET /api/ai/skills/resolve` | `JsonNode` |
| `register(appId, name, owner, desc)` | `POST /api/ai/register` | `RegisterResult`（含令牌） |
| `handshake(appId)` / `ping()` | `/api/ai/handshake` / `/actuator/health` | `HandshakeResult` / `boolean` |
| `OvanthConnectorClient.invoke(id, range, extVer, limit)` | `POST /api/connectors/invoke` | `JsonNode` |
