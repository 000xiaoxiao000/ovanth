package com.ovanth.service.capability.repository;

import com.ovanth.service.capability.domain.Capability;
import com.ovanth.service.capability.domain.CapabilityKind;
import com.ovanth.service.capability.domain.CapabilityVersion;
import com.ovanth.service.capability.domain.ResolvedCapability;
import com.ovanth.service.capability.dto.CapabilityDetail;
import com.ovanth.service.capability.dto.CapabilityUpsertRequest;
import com.ovanth.service.capability.dto.CapabilityVersionUpsertRequest;
import com.ovanth.service.capability.service.CapabilityBindingService;
import com.ovanth.service.capability.service.CapabilityCatalogService;
import com.ovanth.service.capability.service.CapabilityCommandService;
import com.ovanth.service.capability.service.CapabilityResolveService;
import com.ovanth.service.model.AiTaskRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 真实 H2 + Flyway 全量迁移（V1→V9）集成测试（设计 T03 验收标准）：
 * P9 唯一约束（intent='' 与 NULL）、四级解析链、发布/归档自动切换、类型校验。
 */
@SpringBootTest
@Transactional
class CapabilityRepositoryIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private CapabilityRepository capabilityRepository;

    @Autowired
    private CapabilityVersionRepository versionRepository;

    @Autowired
    private CapabilityCommandService commandService;

    @Autowired
    private CapabilityCatalogService catalogService;

    @Autowired
    private CapabilityBindingService bindingService;

    @Autowired
    private CapabilityResolveService resolveService;

    @Test
    void migrationsAppliedToNewSchema() {
        Integer skillCount = jdbc.queryForObject("SELECT COUNT(*) FROM ovanth.ai_skill", Integer.class);
        assertThat(skillCount).isNotNull();
        Integer versionCount = jdbc.queryForObject("SELECT COUNT(*) FROM ovanth.ai_skill_version", Integer.class);
        assertThat(versionCount).isNotNull();
        Integer bindingCount = jdbc.queryForObject("SELECT COUNT(*) FROM ovanth.ai_skill_binding", Integer.class);
        assertThat(bindingCount).isNotNull();
        // ai_file 新列存在（H2 DATABASE_TO_LOWER=TRUE → information_schema 全小写）
        Integer fileCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_name = 'ai_file' AND column_name = 'storage_type'",
                Integer.class);
        assertThat(fileCount).isEqualTo(1);
        Integer statusColumn = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_name = 'ai_file' AND column_name = 'status'",
                Integer.class);
        assertThat(statusColumn).isEqualTo(1);
    }

    @Test
    void p9UniqueConstraintRejectsDuplicateEmptyIntentBinding() {
        insertBindingDirect("tenant-p9", "app-1", "", "skill_x", true, 100);
        // 绕过仓储层「先查后写」，直接再插同 key 行：DB 唯一约束必须兜底拒绝
        assertThatThrownBy(() -> insertBindingDirect("tenant-p9", "app-1", "", "skill_x", true, 100))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void p9NullIntentIsRejectedByNotNullConstraint() {
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO ovanth.ai_skill_binding (tenant_id, application_id, intent, skill_key, enabled, priority) " +
                        "VALUES (?, ?, NULL, ?, TRUE, 100)",
                "tenant-p9n", "app-1", "skill_y"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void resolveChainPrefersExactApplicationAndIntent() {
        createCapabilityWithBinding("tenant-resolve", "skill_exact", "app-1", "intent-x", 100);
        createCapabilityWithBinding("tenant-resolve", "skill_app", "app-1", "", 100);
        createCapabilityWithBinding("tenant-resolve", "skill_intent", "*", "intent-x", 100);
        createCapabilityWithBinding("tenant-resolve", "skill_fallback", "*", "", 900);

        ResolvedCapability resolved = resolveService.resolve("tenant-resolve", request("app-1", "intent-x"));
        assertThat(resolved).isNotNull();
        assertThat(resolved.skillKey()).isEqualTo("skill_exact");

        // 无精确 intent → 应用级默认
        ResolvedCapability appLevel = resolveService.resolve("tenant-resolve", request("app-1", "intent-other"));
        assertThat(appLevel.skillKey()).isEqualTo("skill_app");

        // 其他应用 + 精确 intent → 意图级跨应用
        ResolvedCapability intentLevel = resolveService.resolve("tenant-resolve", request("app-2", "intent-x"));
        assertThat(intentLevel.skillKey()).isEqualTo("skill_intent");

        // 其他应用 + 其他意图 → 租户兜底
        ResolvedCapability fallback = resolveService.resolve("tenant-resolve", request("app-2", "intent-other"));
        assertThat(fallback.skillKey()).isEqualTo("skill_fallback");
    }

    @Test
    void archiveCurrentAutoSwitchesToLatestOtherPublished() {
        commandService.createOrUpdate("tenant-arc", new CapabilityUpsertRequest(
                "arc_skill", "归档测试", CapabilityKind.PROMPT, null, true));
        commandService.saveVersion("tenant-arc", "arc_skill", versionReq("v1", "指令一", false));
        commandService.saveVersion("tenant-arc", "arc_skill", versionReq("v2", "指令二", false));
        commandService.publish("tenant-arc", "arc_skill", "v1");
        commandService.publish("tenant-arc", "arc_skill", "v2");

        Capability before = capabilityRepository.findByKey("tenant-arc", "arc_skill").orElseThrow();
        CapabilityVersion v2 = versionRepository.findBySkillAndVersion(before.id(), "v2").orElseThrow();
        assertThat(before.currentVersionId()).isEqualTo(v2.id());

        commandService.archive("tenant-arc", "arc_skill", "v2");

        Capability after = capabilityRepository.findByKey("tenant-arc", "arc_skill").orElseThrow();
        CapabilityVersion v1 = versionRepository.findBySkillAndVersion(after.id(), "v1").orElseThrow();
        assertThat(after.currentVersionId()).isEqualTo(v1.id());
        assertThat(versionRepository.findById(v2.id()).orElseThrow().status().name()).isEqualTo("ARCHIVED");
    }

    @Test
    void archiveLastPublishedSetsCurrentNull() {
        commandService.createOrUpdate("tenant-arc2", new CapabilityUpsertRequest(
                "arc2_skill", "归档测试2", CapabilityKind.PROMPT, null, true));
        commandService.saveVersion("tenant-arc2", "arc2_skill", versionReq("v1", "指令", false));
        commandService.publish("tenant-arc2", "arc2_skill", "v1");

        commandService.archive("tenant-arc2", "arc2_skill", "v1");

        Capability after = capabilityRepository.findByKey("tenant-arc2", "arc2_skill").orElseThrow();
        assertThat(after.currentVersionId()).isNull();
    }

    @Test
    void promptCapabilityRejectsToolPolicy() {
        commandService.createOrUpdate("tenant-val", new CapabilityUpsertRequest(
                "val_skill", "校验测试", CapabilityKind.PROMPT, null, true));
        assertThatThrownBy(() -> commandService.saveVersion("tenant-val", "val_skill",
                new CapabilityVersionUpsertRequest("v1", "指令", "{\"tools\":[]}", null, null,
                        com.ovanth.service.capability.domain.VersionSource.MANUAL, null, null, false)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("tool_policy must be empty");
    }

    @Test
    void catalogDetailReturnsVersionsWithSourceFileFlag() {
        commandService.createOrUpdate("tenant-cat", new CapabilityUpsertRequest(
                "cat_skill", "目录测试", CapabilityKind.PROMPT, "说明", true));
        commandService.saveVersion("tenant-cat", "cat_skill",
                new CapabilityVersionUpsertRequest("v1", "指令", null, null, null,
                        com.ovanth.service.capability.domain.VersionSource.FILE_IMPORT,
                        "nonexistent-file-id", "digest", true));

        CapabilityDetail detail = catalogService.detail("tenant-cat", "cat_skill");

        assertThat(detail.summary().skillKey()).isEqualTo("cat_skill");
        assertThat(detail.summary().currentVersion()).isEqualTo("v1");
        assertThat(detail.summary().versionCount()).isEqualTo(1);
        assertThat(detail.versions()).hasSize(1);
        // 弱引用 LEFT JOIN：源文件不存在 → sourceFileMissing=true（不报错）
        assertThat(detail.versions().get(0).sourceFileMissing()).isTrue();
        assertThat(detail.versions().get(0).sourceFileId()).isEqualTo("nonexistent-file-id");
    }

    @Test
    void resolveCurrentVersionNullThrowsNotPublished() {
        commandService.createOrUpdate("tenant-np", new CapabilityUpsertRequest(
                "np_skill", "未发布", CapabilityKind.PROMPT, null, true));
        commandService.saveVersion("tenant-np", "np_skill",
                new CapabilityVersionUpsertRequest("v1", "指令", null, null, null,
                        com.ovanth.service.capability.domain.VersionSource.MANUAL, null, null, false));
        // 未发布 → current_version_id NULL → resolve 抛 CapabilityNotPublishedException
        assertThatThrownBy(() -> resolveService.resolve("tenant-np",
                requestWithKey("app-1", "intent-1", "np_skill")))
                .isInstanceOf(com.ovanth.service.capability.domain.exception.CapabilityNotPublishedException.class);
    }

    private void createCapabilityWithBinding(String tenant, String skillKey, String appId, String intent, int priority) {
        commandService.createOrUpdate(tenant, new CapabilityUpsertRequest(
                skillKey, skillKey, CapabilityKind.PROMPT, null, true));
        commandService.saveVersion(tenant, skillKey, versionReq("v1", "指令-" + skillKey, true));
        bindingService.save(tenant, new com.ovanth.service.capability.dto.BindingUpsertRequest(
                appId, intent, skillKey, true, priority, null));
    }

    private void insertBindingDirect(String tenant, String appId, String intent, String skillKey,
                                     boolean enabled, int priority) {
        jdbc.update("INSERT INTO ovanth.ai_skill_binding " +
                        "(tenant_id, application_id, intent, skill_key, enabled, priority) VALUES (?, ?, ?, ?, ?, ?)",
                tenant, appId, intent, skillKey, enabled, priority);
    }

    private CapabilityVersionUpsertRequest versionReq(String version, String instruction, boolean publish) {
        return new CapabilityVersionUpsertRequest(version, instruction, null, null, null,
                com.ovanth.service.capability.domain.VersionSource.MANUAL, null, null, publish);
    }

    private AiTaskRequest request(String applicationId, String intent) {
        return requestWithKey(applicationId, intent, null);
    }

    private AiTaskRequest requestWithKey(String applicationId, String intent, String skillKey) {
        AiTaskRequest req = new AiTaskRequest();
        req.setApplicationId(applicationId);
        req.setIntent(intent);
        req.setSkillKey(skillKey);
        return req;
    }
}
