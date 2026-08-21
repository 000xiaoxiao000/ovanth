# 业务线接入模块设计（ovanth 通用 AI 平台 · token 重构版）

## 1. 需求澄清与方向

最初的实现偏向「平台反向登记 / 自动发现业务线 + 按模型维度精控」，与真实需求不符。经复核，真实需求是：

1. **业务线主动告知平台**：业务线（如 ourAccurateTest）调用平台接口**主动上报**自己是什么业务线、负责人等元信息。
2. **平台以 token 为凭证控制供给**：平台在业务线注册时**签发令牌**，业务线每次调用 AI 能力必须携带该令牌；平台可通过「停用业务线 / 吊销令牌 / 重置令牌」三种动作，决定是否继续提供 AI 能力。

关键修正点：

- **注册方向翻转**：从「平台管理员手填 + 平台扫描调用日志自动发现」改为「业务线调用 `POST /api/ai/register` 自报」。控制台退化为查看 + 管控面板。
- **token 是核心控制手柄**：`application_registry` 增加 `token`（SHA-256 摘要）；调用入口校验「已注册 + 启用 + 令牌有效」，否则 403。吊销令牌即断供。
- **收敛过度设计**：删除阶段 2 的「业务线 × 模型精确矩阵 + 按模型授权」（V12 的 `application_model_access` 表、`ai_draft.model_provider_id` 列），模型路由回到单一默认 provider。

## 2. 信息架构

- 导航并入「平台设置」分组：`模型设置 → 平台信息 → 业务线接入`（`/applications`，图标 `LayersIcon`）。
- 业务线接入页面：`StatCard` 汇总 + `DataTable` 列表 + 新增/编辑 `Drawer` 表单 + 详情 `Drawer`（令牌状态与管控）。
- 业务线侧（调用方）通过 `ovanth-client` 的 `register(...)` 主动注册，`handshake(...)` 自检。

## 3. 数据模型

| 表 | 迁移 | 作用 |
|---|---|---|
| `application_registry` | V11 建表；V13 加 `token` 列 | 业务线注册表，`(tenant_id, application_id)` 唯一；`token` 存 SHA-256 摘要 |
| `ai_draft` | V12 曾加 `model_provider_id`，V13 回退删除 | 仅保留调用记录，不再绑定模型 provider |

> 阶段 2 的 `application_model_access` 表在 V13 中已删除。

## 4. 业务线主动注册（核心流程）

- `POST /api/ai/register`（仅需 `X-Tenant-Id` 头）：业务线上报 `applicationId / name / owner / description`。
- `ApplicationRegistrationService.register` 生成随机令牌，入库仅存 SHA-256 摘要，状态置 `ACTIVE`，**明文令牌仅在响应返回一次**。
- 业务线把令牌配置到 `ovanth.application-token`，`OvanthDraftClient` 自动在 `X-Application-Token` 头携带。
- 重复注册 = 重新签发令牌并恢复 ACTIVE（幂等）。

## 5. 调用准入（令牌校验，默认常开）

`ApplicationAccessService.check(tenant, applicationId, rawToken)` 在 `AgentRunner.submit/execute` 入口调用，校验链：

1. 已注册（否则 403：请先 register）
2. 状态 `ACTIVE`（否则 403：已停用）
3. 已签发令牌（否则 403：令牌已吊销）
4. 携带令牌与摘要匹配（否则 403：令牌无效）

任一不满足抛 `SecurityException`，由 `GlobalExceptionHandler` 转 403。

## 6. 平台侧管控（控制台）

- 列表 / 详情：展示注册信息、令牌状态（已签发 / 已吊销）、调用统计。
- **停用**：`POST /{id}/deactivate` → 状态 `INACTIVE`，调用 403。
- **吊销令牌**：`POST /{id}/revoke-token` → 清空 `token`，调用 403（历史记录保留）。
- **重置令牌**：`POST /{id}/rotate-token` → 生成新令牌并恢复 `ACTIVE`，明文令牌仅返回一次。
- 新增业务线（首次）时平台同时签发令牌并在响应返回，管理员需转交业务线。

## 7. 业务线侧自检

- `GET /api/ai/handshake?applicationId=` + `X-Application-Token` 头：返回 `registered / active / tokenValid / allowed / reason`，仅需 `X-Tenant-Id` 头、永远 200、不阻断。
- `OvanthDraftClient.handshake(appId)` 解析上述字段，与 `ping()`（仅探存活）互补。

## 8. 关键 API 清单

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/ai/register` | 业务线主动注册，返回明文令牌 |
| GET | `/api/ai/handshake?applicationId=` | 业务线自检（令牌有效性） |
| POST | `/api/ai/tasks`、`/api/ai/execute` | AI 调用，需 `X-Application-Token` 头 |
| GET | `/api/console/applications` | 业务线列表（含令牌状态 + 统计） |
| POST | `/api/console/applications` | 新增/更新业务线（首次签发令牌） |
| GET | `/api/console/applications/{id}` | 详情（令牌状态 + 统计） |
| POST | `/api/console/applications/{id}/deactivate` | 停用 |
| POST | `/api/console/applications/{id}/revoke-token` | 吊销令牌 |
| POST | `/api/console/applications/{id}/rotate-token` | 重置令牌（返回新明文令牌） |

## 9. 安全说明

- 令牌明文只在注册/重置时一次性返回，入库仅存 SHA-256 摘要；校验用 `MessageDigest.isEqual` 防时序攻击。
- `X-Application-Token` 为调用方身份凭证，与 `X-Tenant-Id`（租户）配合定位 `(tenant, application)`。

## 10. 后续（可选，未实现）

- 未注册业务线允许调用但仅限受限模型 + quota（沙箱模式 `STRICT / SANDBOX / PERMISSIVE`）。
- token 用量统计（在 `ai_draft` 记录 token 数 / 按业务线聚合配额）。
- 按模型授权（如确需）可作为独立扩展，不在本次范围内。
