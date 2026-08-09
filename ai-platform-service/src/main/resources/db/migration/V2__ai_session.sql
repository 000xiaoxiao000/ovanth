-- 会话记忆：为 ai_draft 增加 session_id，支持按调用方会话聚合历史任务（人在回路可追溯同一会话的多轮草稿）。
ALTER TABLE ai_platform.ai_draft ADD COLUMN IF NOT EXISTS session_id VARCHAR(64);

CREATE INDEX IF NOT EXISTS idx_ai_draft_session
    ON ai_platform.ai_draft (session_id, created_at DESC);
