-- V4 created this constraint without an explicit name. H2 assigns
-- CONSTRAINT_INDEX_B, so V5 could not remove it by the PostgreSQL name.
-- Keep uniqueness at the skill-version level instead.
ALTER TABLE ai_platform.ai_skill
    DROP CONSTRAINT IF EXISTS CONSTRAINT_INDEX_B;

ALTER TABLE ai_platform.ai_skill
    DROP CONSTRAINT IF EXISTS "CONSTRAINT_B7";

DROP INDEX IF EXISTS ai_platform.CONSTRAINT_INDEX_B;
