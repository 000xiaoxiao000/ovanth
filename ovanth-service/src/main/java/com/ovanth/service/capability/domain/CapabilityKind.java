package com.ovanth.service.capability.domain;

/**
 * 能力类型（设计 §3.1 / §7.2）。对应 DB 列 {@code ai_skill.skill_type}。
 */
public enum CapabilityKind {
    PROMPT,
    TOOL,
    FLOW
}
