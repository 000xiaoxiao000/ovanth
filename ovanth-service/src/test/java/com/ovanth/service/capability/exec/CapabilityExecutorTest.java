package com.ovanth.service.capability.exec;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ovanth.service.capability.domain.Capability;
import com.ovanth.service.capability.domain.CapabilityKind;
import com.ovanth.service.capability.domain.CapabilityVersion;
import com.ovanth.service.capability.domain.ResolvedCapability;
import com.ovanth.service.capability.domain.VersionStatus;
import com.ovanth.service.capability.domain.exception.CapabilityNotExecutableException;
import com.ovanth.service.config.CapabilityProperties;
import com.ovanth.service.model.AiTaskRequest;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 执行分流测试（设计 T04 验收标准）：
 * PROMPT system prompt 与重构前逐字符一致；TOOL 降级标记 + 工具清单注入；FLOW REJECT/DEGRADE。
 */
class CapabilityExecutorTest {

    private final PromptCapabilityExecutor promptExecutor = new PromptCapabilityExecutor();

    @Test
    void promptSystemPromptMatchesLegacyByteForByte() {
        Capability capability = capability(CapabilityKind.PROMPT, "my_skill", "我的技能", "这是技能说明", true);
        CapabilityVersion version = version("v2", "你必须按步骤执行。");
        ResolvedCapability resolved = new ResolvedCapability(capability, version, null);

        AiTaskRequest request = new AiTaskRequest();
        request.setContext(Map.of("system", "你是通用助手。"));

        ExecutionPlan plan = promptExecutor.plan(resolved, request);

        // 与重构前 ResolvedSkill.buildSystemPrompt 的逐字符输出一致（硬约束）
        String expected = "技能名称：我的技能\n"
                + "技能说明：这是技能说明\n"
                + "执行要求：你必须按步骤执行。\n"
                + "\n"
                + "你是通用助手。";
        assertThat(plan.systemPrompt()).isEqualTo(expected);
        assertThat(plan.degraded()).isFalse();
        assertThat(plan.declaredTools()).isEmpty();
    }

    @Test
    void promptFallsBackToDefaultBasePromptWhenContextEmpty() {
        ResolvedCapability resolved = new ResolvedCapability(
                capability(CapabilityKind.PROMPT, "k", "n", null, true),
                version("v1", "指令"),
                null);
        AiTaskRequest request = new AiTaskRequest();
        request.setContext(new LinkedHashMap<>());
        ExecutionPlan plan = promptExecutor.plan(resolved, request);
        assertThat(plan.systemPrompt()).endsWith("\nYou are a helpful AI assistant.");
    }

    @Test
    void toolExecutorParsesPolicyInjectsToolsAndMarksDegraded() throws Exception {
        ToolCapabilityExecutor toolExecutor = new ToolCapabilityExecutor(new ObjectMapper(), promptExecutor);
        String toolPolicy = "{\"tools\":[{\"name\":\"query_asset\",\"desc\":\"查资产\"},{\"name\":\"send_notice\"}]}";
        ResolvedCapability resolved = new ResolvedCapability(
                capability(CapabilityKind.TOOL, "tool_skill", "工具技能", null, true),
                version("v1", null, toolPolicy),
                null);
        AiTaskRequest request = new AiTaskRequest();
        request.setContext(Map.of("system", "base"));

        ExecutionPlan plan = toolExecutor.plan(resolved, request);

        assertThat(plan.degraded()).isTrue();
        assertThat(plan.degradeReason()).isEqualTo("TOOL_ORCHESTRATION_NOT_IMPLEMENTED");
        assertThat(plan.declaredTools()).containsExactly("query_asset", "send_notice");
        assertThat(plan.systemPrompt()).contains("- query_asset").contains("- send_notice");
        assertThat(plan.systemPrompt()).endsWith("\nbase");
    }

    @Test
    void toolExecutorRejectsPolicyWithoutToolsArray() {
        ToolCapabilityExecutor toolExecutor = new ToolCapabilityExecutor(new ObjectMapper(), promptExecutor);
        ResolvedCapability resolved = new ResolvedCapability(
                capability(CapabilityKind.TOOL, "t", "t", null, true),
                version("v1", null, "{\"foo\":\"bar\"}"),
                null);
        assertThatThrownBy(() -> toolExecutor.plan(resolved, new AiTaskRequest()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("tools");
    }

    @Test
    void flowExecutorRejectsByDefault() {
        CapabilityProperties properties = new CapabilityProperties(); // 默认 REJECT
        FlowCapabilityExecutor flowExecutor = new FlowCapabilityExecutor(properties, promptExecutor);
        ResolvedCapability resolved = new ResolvedCapability(
                capability(CapabilityKind.FLOW, "flow_skill", "流程技能", null, true),
                version("v1", null, null, "{\"steps\":[]}"),
                null);
        assertThatThrownBy(() -> flowExecutor.plan(resolved, new AiTaskRequest()))
                .isInstanceOf(CapabilityNotExecutableException.class)
                .hasMessageContaining("FLOW_NOT_SUPPORTED");
    }

    @Test
    void flowExecutorDegradesToPromptWhenConfigured() {
        CapabilityProperties properties = new CapabilityProperties();
        properties.setFlowStrategy("DEGRADE_TO_PROMPT");
        FlowCapabilityExecutor flowExecutor = new FlowCapabilityExecutor(properties, promptExecutor);
        ResolvedCapability resolved = new ResolvedCapability(
                capability(CapabilityKind.FLOW, "flow_skill", "流程技能", "desc", true),
                version("v1", "流程指令"),
                null);
        AiTaskRequest request = new AiTaskRequest();
        request.setContext(Map.of("system", "base"));
        ExecutionPlan plan = flowExecutor.plan(resolved, request);
        assertThat(plan.degraded()).isTrue();
        assertThat(plan.degradeReason()).isEqualTo("FLOW_NOT_SUPPORTED");
        assertThat(plan.systemPrompt()).contains("流程指令");
    }

    private Capability capability(CapabilityKind kind, String key, String name, String description, boolean enabled) {
        return new Capability(1L, "default", key, name, kind, description, enabled, 1L, null, null);
    }

    private CapabilityVersion version(String version, String instruction) {
        return version(version, instruction, null, null);
    }

    private CapabilityVersion version(String version, String instruction, String toolPolicy) {
        return version(version, instruction, toolPolicy, null);
    }

    private CapabilityVersion version(String version, String instruction, String toolPolicy, String flowConfig) {
        return new CapabilityVersion(1L, "default", 1L, version, VersionStatus.PUBLISHED,
                instruction, toolPolicy, flowConfig, null, com.ovanth.service.capability.domain.VersionSource.MANUAL,
                null, null, null, null, null);
    }
}
