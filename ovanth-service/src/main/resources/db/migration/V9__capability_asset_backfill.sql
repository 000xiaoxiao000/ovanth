-- V9 — 数据回填 + 换名（必须与新代码同批上线）
-- 设计依据：docs/design/capability-asset-redesign.md §11.2
--
-- 【上线前必跑 detect SQL（U1）】若返回非空，先人工归一同 key 的 name/type/description 再执行本迁移：
--   SELECT tenant_id, skill_key,
--          COUNT(DISTINCT skill_name || '|' || skill_type || '|' || COALESCE(description, '')) AS variants
--     FROM ovanth.ai_skill
--    GROUP BY tenant_id, skill_key
--   HAVING COUNT(DISTINCT skill_name || '|' || skill_type || '|' || COALESCE(description, '')) > 1;
--
-- 【迁移后断言】
--   SELECT tenant_id, skill_key, COUNT(*) FROM ovanth.ai_skill GROUP BY 1,2 HAVING COUNT(*) > 1;  -- 0 行
--   SELECT COUNT(*) FROM ovanth.ai_skill WHERE current_version_id IS NULL;  -- 与迁移前「无 is_default 行的 skill_key 数」一致

-- 3.1 能力主档：每个 (tenant, skill_key) 保留一行
INSERT INTO ovanth.ai_skill_v2 (tenant_id, skill_key, skill_name, skill_type, description, enabled, created_at, updated_at)
SELECT s.tenant_id, s.skill_key, s.skill_name, s.skill_type, s.description,
       TRUE,
       MIN(s.created_at), MAX(s.updated_at)
  FROM ovanth.ai_skill s
 GROUP BY s.tenant_id, s.skill_key, s.skill_name, s.skill_type, s.description;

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
-- 注（相对设计文档的加固）：旧表因 P9 可能存在 (tenant, application, COALESCE(intent,''), skill_key)
-- 重复行，直接插入会撞上 uk_ai_skill_binding_v2。这里用 ROW_NUMBER 去重，保留 is_default 优先、
-- id 最小的一行——被丢弃的重复行在旧实现中本就无法被稳定命中，语义不变。
INSERT INTO ovanth.ai_skill_binding_v2
       (tenant_id, application_id, intent, skill_key, enabled, priority, bind_config, created_at, updated_at)
SELECT t.tenant_id, t.application_id, t.intent, t.skill_key, t.enabled, t.priority,
       t.bind_config, t.created_at, t.updated_at
  FROM (SELECT b.tenant_id, b.application_id, COALESCE(b.intent, '') AS intent, b.skill_key, b.enabled,
               CASE WHEN b.is_default = TRUE THEN 10 ELSE 100 END AS priority,
               b.bind_config, b.created_at, b.updated_at,
               ROW_NUMBER() OVER (PARTITION BY b.tenant_id, b.application_id, COALESCE(b.intent, ''), b.skill_key
                                  ORDER BY b.is_default DESC, b.id) AS rn
          FROM ovanth.ai_skill_binding b) t
 WHERE t.rn = 1;

-- 3.5 【行为兼容关键】原 findDefaultSkill 的隐式租户兜底 → 显式通配绑定
INSERT INTO ovanth.ai_skill_binding_v2 (tenant_id, application_id, intent, skill_key, enabled, priority)
SELECT t.tenant_id, '*', '', t.skill_key, TRUE, 900
  FROM (SELECT s.tenant_id, s.skill_key,
               ROW_NUMBER() OVER (PARTITION BY s.tenant_id
                                  ORDER BY s.is_default DESC, s.id) AS rn
          FROM ovanth.ai_skill s WHERE s.enabled = TRUE) t
 WHERE t.rn = 1
   AND NOT EXISTS (SELECT 1 FROM ovanth.ai_skill_binding_v2 b
                    WHERE b.tenant_id = t.tenant_id AND b.application_id = '*' AND b.intent = '');

-- 3.6 ai_file：历史绝对路径标记为 LOCAL_ABS（免配置迁移技巧，见 §11.3）
UPDATE ovanth.ai_file
   SET storage_type = 'LOCAL_ABS', relative_path = storage_path, status = 'ACTIVE'
 WHERE relative_path IS NULL;

-- 3.7 换名（旧表冻结为 legacy，不删，V10 清理）
ALTER TABLE ovanth.ai_skill           RENAME TO ai_skill_legacy;
ALTER TABLE ovanth.ai_skill_binding   RENAME TO ai_skill_binding_legacy;
ALTER TABLE ovanth.ai_skill_v2        RENAME TO ai_skill;
ALTER TABLE ovanth.ai_skill_binding_v2 RENAME TO ai_skill_binding;
