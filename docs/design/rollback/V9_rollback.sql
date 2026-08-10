-- V9 回滚脚本（人工执行，不进 Flyway）
-- 设计依据：docs/design/capability-asset-redesign.md §11.4
-- 适用：V9 已执行、需要回退到旧表结构的场景。
-- 注意：V9 之后新代码写入的能力/版本/绑定数据（ai_skill / ai_skill_version / ai_skill_binding 新结构）
-- 在回滚后不再可见，需人工评估是否保留（回滚后表名带 _v2 后缀，未删除）。

-- 1. 把新结构表换名到旁边（保留现场，便于事后核对）
ALTER TABLE ovanth.ai_skill           RENAME TO ai_skill_v2;
ALTER TABLE ovanth.ai_skill_binding   RENAME TO ai_skill_binding;

-- 2. 换回旧表（V8/V9 从未改写旧表数据，换名即完整恢复）
ALTER TABLE ovanth.ai_skill_legacy          RENAME TO ai_skill;
ALTER TABLE ovanth.ai_skill_binding_legacy  RENAME TO ai_skill_binding;

-- 3. ai_file 的增量列无需回退（旧代码忽略新列）。

-- 4. 如需彻底清理（确认回滚成功后人工执行）：
-- DROP TABLE IF EXISTS ovanth.ai_skill_v2;
-- DROP TABLE IF EXISTS ovanth.ai_skill_version;
-- DROP TABLE IF EXISTS ovanth.ai_skill_binding;
-- DROP TABLE IF EXISTS ovanth.ai_skill_v7_backup;
-- DROP TABLE IF EXISTS ovanth.ai_skill_binding_v7_backup;

-- 5. 若旧表数据在 V9 前曾疑似被污染，可从 V8 备份恢复（正常情况下不需要）：
-- DELETE FROM ovanth.ai_skill;
-- INSERT INTO ovanth.ai_skill SELECT * FROM ovanth.ai_skill_v7_backup;
-- DELETE FROM ovanth.ai_skill_binding;
-- INSERT INTO ovanth.ai_skill_binding SELECT * FROM ovanth.ai_skill_binding_v7_backup;
