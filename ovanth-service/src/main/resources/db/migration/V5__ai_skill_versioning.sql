ALTER TABLE ovanth.ai_skill
    DROP CONSTRAINT IF EXISTS ai_skill_tenant_id_skill_key_key;

ALTER TABLE ovanth.ai_skill
    ADD CONSTRAINT ai_skill_tenant_id_skill_key_version_key
    UNIQUE (tenant_id, skill_key, version);

UPDATE ovanth.ai_skill
SET is_default = TRUE
WHERE published_at IS NULL AND is_default = FALSE;
