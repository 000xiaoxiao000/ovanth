package com.aiplatform.service.skill;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
@SuppressWarnings({"SqlResolve", "SqlNoDataSourceInspection"})
public class SkillRepository {

    private static final String SKILL_TABLE = "ai_platform.ai_skill";
    private static final String BINDING_TABLE = "ai_platform.ai_skill_binding";

    private final JdbcTemplate jdbc;

    public SkillRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<SkillDefinition> listSkills(String tenantId) {
        return jdbc.query("SELECT * FROM " + SKILL_TABLE + " " +
                "WHERE tenant_id = ? " +
                "ORDER BY skill_key, is_default DESC, created_at DESC", this::mapSkill, tenantId);
    }

    public Optional<SkillDefinition> findSkill(String tenantId, String skillKey) {
        return findCurrentSkill(tenantId, skillKey);
    }

    public Optional<SkillDefinition> findSkill(String tenantId, String skillKey, String version) {
        if (!StringUtils.hasText(skillKey) || !StringUtils.hasText(version)) {
            return Optional.empty();
        }
        return jdbc.query("SELECT * FROM " + SKILL_TABLE + " " +
                "WHERE tenant_id = ? AND skill_key = ? AND version = ? AND enabled = TRUE " +
                "LIMIT 1", this::mapSkill, tenantId, skillKey.trim(), version.trim())
                .stream()
                .findFirst();
    }

    public Optional<SkillDefinition> findCurrentSkill(String tenantId, String skillKey) {
        if (!StringUtils.hasText(skillKey)) {
            return Optional.empty();
        }
        return jdbc.query("SELECT * FROM " + SKILL_TABLE + " " +
                "WHERE tenant_id = ? AND skill_key = ? AND enabled = TRUE " +
                "ORDER BY is_default DESC, updated_at DESC, id DESC " +
                "LIMIT 1", this::mapSkill, tenantId, skillKey.trim())
                .stream()
                .findFirst();
    }

    public Optional<SkillDefinition> findDefaultSkill(String tenantId) {
        return jdbc.query("SELECT * FROM " + SKILL_TABLE + " " +
                "WHERE tenant_id = ? AND enabled = TRUE " +
                "ORDER BY is_default DESC, id " +
                "LIMIT 1", this::mapSkill, tenantId)
                .stream()
                .findFirst();
    }

    public void saveSkill(String tenantId, SkillUpsertCommand command) {
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM " + SKILL_TABLE + " " +
                        "WHERE tenant_id = ? AND skill_key = ? AND version = ?",
                Integer.class, tenantId, command.skillKey(), command.version());
        if (existing != null && existing > 0) {
            jdbc.update("UPDATE " + SKILL_TABLE + " " +
                            "SET skill_name = ?, skill_type = ?, description = ?, instruction = ?, " +
                            "tool_policy = ?, enabled = ?, is_default = ?, published_at = ?, " +
                            "updated_at = CURRENT_TIMESTAMP " +
                            "WHERE tenant_id = ? AND skill_key = ? AND version = ?",
                    command.skillName(),
                    command.skillType(),
                    command.description(),
                    emptyToNull(command.instruction()),
                    emptyToNull(command.toolPolicy()),
                    command.enabled(),
                    command.defaultSkill(),
                    command.publishedAt(),
                    tenantId,
                    command.skillKey(),
                    command.version());
        } else {
            jdbc.update("INSERT INTO " + SKILL_TABLE + " " +
                            "(tenant_id, skill_key, skill_name, skill_type, description, instruction, tool_policy, " +
                            "enabled, is_default, version, published_at, updated_at) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                    tenantId,
                    command.skillKey(),
                    command.skillName(),
                    command.skillType(),
                    command.description(),
                    emptyToNull(command.instruction()),
                    emptyToNull(command.toolPolicy()),
                    command.enabled(),
                    command.defaultSkill(),
                    command.version(),
                    command.publishedAt());
        }
        if (command.defaultSkill()) {
            jdbc.update("UPDATE " + SKILL_TABLE + " SET is_default = FALSE WHERE tenant_id = ? AND skill_key = ? AND version <> ?",
                    tenantId, command.skillKey(), command.version());
        }
    }

    public void publishSkill(String tenantId, String skillKey, String version) {
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM " + SKILL_TABLE + " WHERE tenant_id = ? AND skill_key = ? AND version = ?",
                Integer.class, tenantId, skillKey, version);
        if (exists == null || exists == 0) {
            throw new IllegalArgumentException("skill version not found: " + skillKey + "@" + version);
        }
        jdbc.update("UPDATE " + SKILL_TABLE + " SET is_default = FALSE, updated_at = CURRENT_TIMESTAMP WHERE tenant_id = ? AND skill_key = ?",
                tenantId, skillKey);
        jdbc.update("UPDATE " + SKILL_TABLE + " SET is_default = TRUE, published_at = CURRENT_TIMESTAMP, updated_at = CURRENT_TIMESTAMP WHERE tenant_id = ? AND skill_key = ? AND version = ?",
                tenantId, skillKey, version);
    }

    public void setSkillEnabled(String tenantId, String skillKey, String version, boolean enabled) {
        Integer updated = jdbc.update("UPDATE " + SKILL_TABLE + " " +
                        "SET enabled = ?, updated_at = CURRENT_TIMESTAMP " +
                        "WHERE tenant_id = ? AND skill_key = ? AND version = ?",
                enabled, tenantId, skillKey, version);
        if (updated == null || updated == 0) {
            throw new IllegalArgumentException("skill version not found: " + skillKey + "@" + version);
        }
        if (!enabled) {
            promoteReplacementIfCurrentDisabled(tenantId, skillKey, version);
        }
    }

    public void deleteSkillVersion(String tenantId, String skillKey, String version) {
        SkillDefinition target = jdbc.query("SELECT * FROM " + SKILL_TABLE + " " +
                        "WHERE tenant_id = ? AND skill_key = ? AND version = ? " +
                        "LIMIT 1",
                this::mapSkill, tenantId, skillKey, version)
                .stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("skill version not found: " + skillKey + "@" + version));

        SkillDefinition replacement = null;
        if (target.defaultSkill()) {
            replacement = jdbc.query("SELECT * FROM " + SKILL_TABLE + " " +
                            "WHERE tenant_id = ? AND skill_key = ? AND version <> ? " +
                            "ORDER BY enabled DESC, updated_at DESC, id DESC " +
                            "LIMIT 1",
                    this::mapSkill, tenantId, skillKey, version)
                    .stream()
                    .findFirst()
                    .orElse(null);
        }

        jdbc.update("DELETE FROM " + SKILL_TABLE + " WHERE tenant_id = ? AND skill_key = ? AND version = ?",
                tenantId, skillKey, version);

        if (replacement != null) {
            jdbc.update("UPDATE " + SKILL_TABLE + " SET is_default = TRUE, published_at = CURRENT_TIMESTAMP, updated_at = CURRENT_TIMESTAMP " +
                            "WHERE tenant_id = ? AND skill_key = ? AND version = ?",
                    tenantId, skillKey, replacement.version());
            return;
        }

        Integer remaining = jdbc.queryForObject("SELECT COUNT(*) FROM " + SKILL_TABLE + " WHERE tenant_id = ? AND skill_key = ?",
                Integer.class, tenantId, skillKey);
        if (remaining == null || remaining == 0) {
            jdbc.update("DELETE FROM " + BINDING_TABLE + " WHERE tenant_id = ? AND skill_key = ?", tenantId, skillKey);
        }
    }

    public List<SkillDefinition> listSkillVersions(String tenantId, String skillKey) {
        return jdbc.query("SELECT * FROM " + SKILL_TABLE + " " +
                "WHERE tenant_id = ? AND skill_key = ? " +
                "ORDER BY is_default DESC, created_at DESC", this::mapSkill, tenantId, skillKey);
    }

    private void promoteReplacementIfCurrentDisabled(String tenantId, String skillKey, String version) {
        SkillDefinition disabledCurrent = jdbc.query("SELECT * FROM " + SKILL_TABLE + " " +
                        "WHERE tenant_id = ? AND skill_key = ? AND version = ? AND is_default = TRUE " +
                        "LIMIT 1",
                this::mapSkill, tenantId, skillKey, version)
                .stream()
                .findFirst()
                .orElse(null);
        if (disabledCurrent == null) {
            return;
        }
        SkillDefinition replacement = jdbc.query("SELECT * FROM " + SKILL_TABLE + " " +
                        "WHERE tenant_id = ? AND skill_key = ? AND version <> ? AND enabled = TRUE " +
                        "ORDER BY updated_at DESC, id DESC " +
                        "LIMIT 1",
                this::mapSkill, tenantId, skillKey, version)
                .stream()
                .findFirst()
                .orElse(null);
        if (replacement == null) {
            return;
        }
        jdbc.update("UPDATE " + SKILL_TABLE + " SET is_default = FALSE, updated_at = CURRENT_TIMESTAMP " +
                "WHERE tenant_id = ? AND skill_key = ?", tenantId, skillKey);
        jdbc.update("UPDATE " + SKILL_TABLE + " SET is_default = TRUE, published_at = CURRENT_TIMESTAMP, updated_at = CURRENT_TIMESTAMP " +
                "WHERE tenant_id = ? AND skill_key = ? AND version = ?", tenantId, skillKey, replacement.version());
    }

    public List<SkillBinding> listBindings(String tenantId, String applicationId) {
        return jdbc.query("SELECT * FROM " + BINDING_TABLE + " " +
                "WHERE tenant_id = ? AND application_id = ? " +
                "ORDER BY is_default DESC, intent NULLS FIRST, skill_key", this::mapBinding, tenantId, applicationId);
    }

    public Optional<SkillBinding> findBinding(String tenantId, String applicationId, String intent) {
        if (!StringUtils.hasText(applicationId)) {
            return Optional.empty();
        }
        String trimmedIntent = StringUtils.hasText(intent) ? intent.trim() : null;
        if (trimmedIntent != null) {
            List<SkillBinding> bindings = jdbc.query("SELECT * FROM " + BINDING_TABLE + " " +
                            "WHERE tenant_id = ? AND application_id = ? AND enabled = TRUE " +
                            "AND (intent = ? OR intent IS NULL) " +
                            "ORDER BY CASE WHEN intent = ? THEN 0 ELSE 1 END, is_default DESC, id " +
                            "LIMIT 1",
                    this::mapBinding,
                    tenantId, applicationId, trimmedIntent, trimmedIntent);
            return bindings.stream().findFirst();
        }
        return jdbc.query("SELECT * FROM " + BINDING_TABLE + " " +
                "WHERE tenant_id = ? AND application_id = ? AND enabled = TRUE AND intent IS NULL " +
                "ORDER BY is_default DESC, id " +
                "LIMIT 1", this::mapBinding, tenantId, applicationId)
                .stream()
                .findFirst();
    }

    public void saveBinding(String tenantId, SkillBindingCommand command) {
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM " + BINDING_TABLE + " " +
                        "WHERE tenant_id = ? AND application_id = ? AND COALESCE(intent, '') = COALESCE(?, '') AND skill_key = ?",
                Integer.class,
                tenantId, command.applicationId(), emptyToNull(command.intent()), command.skillKey());
        if (existing != null && existing > 0) {
            jdbc.update("UPDATE " + BINDING_TABLE + " " +
                            "SET enabled = ?, is_default = ?, bind_config = ?, updated_at = CURRENT_TIMESTAMP " +
                            "WHERE tenant_id = ? AND application_id = ? AND COALESCE(intent, '') = COALESCE(?, '') AND skill_key = ?",
                    command.enabled(),
                    command.defaultBinding(),
                    emptyToNull(command.bindConfig()),
                    tenantId,
                    command.applicationId(),
                    emptyToNull(command.intent()),
                    command.skillKey());
        } else {
            jdbc.update("INSERT INTO " + BINDING_TABLE + " " +
                            "(tenant_id, application_id, intent, skill_key, enabled, is_default, bind_config, updated_at) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                    tenantId,
                    command.applicationId(),
                    emptyToNull(command.intent()),
                    command.skillKey(),
                    command.enabled(),
                    command.defaultBinding(),
                    emptyToNull(command.bindConfig()));
        }
        if (command.defaultBinding()) {
            jdbc.update("UPDATE " + BINDING_TABLE + " " +
                            "SET is_default = FALSE " +
                            "WHERE tenant_id = ? AND application_id = ? AND skill_key <> ? AND COALESCE(intent, '') = COALESCE(?, '')",
                    tenantId, command.applicationId(), command.skillKey(), emptyToNull(command.intent()));
        }
    }

    private SkillDefinition mapSkill(ResultSet rs, int rowNum) throws SQLException {
        return new SkillDefinition(
                rs.getLong("id"),
                rs.getString("tenant_id"),
                rs.getString("skill_key"),
                rs.getString("skill_name"),
                rs.getString("skill_type"),
                rs.getString("description"),
                rs.getString("instruction"),
                rs.getString("tool_policy"),
                rs.getBoolean("enabled"),
                rs.getBoolean("is_default"),
                rs.getString("version"),
                getOffsetDateTime(rs, "created_at"),
                getOffsetDateTime(rs, "updated_at"),
                getOffsetDateTime(rs, "published_at"));
    }

    private SkillBinding mapBinding(ResultSet rs, int rowNum) throws SQLException {
        return new SkillBinding(
                rs.getLong("id"),
                rs.getString("tenant_id"),
                rs.getString("application_id"),
                rs.getString("intent"),
                rs.getString("skill_key"),
                rs.getBoolean("enabled"),
                rs.getBoolean("is_default"),
                rs.getString("bind_config"),
                getOffsetDateTime(rs, "created_at"),
                getOffsetDateTime(rs, "updated_at"));
    }

    private OffsetDateTime getOffsetDateTime(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class);
    }

    private String emptyToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    public record SkillUpsertCommand(
            String skillKey,
            String skillName,
            String skillType,
            String description,
            String instruction,
            String toolPolicy,
            boolean enabled,
            boolean defaultSkill,
            String version,
            OffsetDateTime publishedAt) {
    }

    public record SkillBindingCommand(
            String applicationId,
            String intent,
            String skillKey,
            boolean enabled,
            boolean defaultBinding,
            String bindConfig) {
    }
}
