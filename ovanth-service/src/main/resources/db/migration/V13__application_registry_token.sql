-- 业务线接入重构：以 token 作为接入凭证，回退阶段2的「按模型维度」扩展
-- 设计：业务线调用 /api/ai/register 主动上报身份，平台签发 token；
--      每次 AI 调用携带 X-Application-Token，平台校验「已注册 + 启用 + token 有效」才放行。

-- 1) application_registry 增加 token（SHA-256 摘要；仅注册/重置时写入，调用校验时比对）
ALTER TABLE ovanth.application_registry ADD COLUMN IF NOT EXISTS token VARCHAR(128);

CREATE INDEX IF NOT EXISTS idx_application_registry_token
    ON ovanth.application_registry (tenant_id, token);

-- 2) 回退阶段2：删除业务线 × 模型授权表
DROP TABLE IF EXISTS ovanth.application_model_access;

-- 3) 回退阶段2：删除 ai_draft 的 model_provider_id 列（模型路由不再绑定到业务线）
ALTER TABLE ovanth.ai_draft DROP COLUMN IF EXISTS model_provider_id;
