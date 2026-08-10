package com.ovanth.service.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 能力执行配置（设计 §7.2）。前缀 {@code ovanth.capability}。
 */
@ConfigurationProperties(prefix = "ovanth.capability")
public class CapabilityProperties {

    /** FLOW 类型执行策略：REJECT（默认，拒绝执行）| DEGRADE_TO_PROMPT（按 PROMPT 降级）。 */
    private String flowStrategy = "REJECT";

    public String getFlowStrategy() {
        return flowStrategy;
    }

    public void setFlowStrategy(String flowStrategy) {
        this.flowStrategy = flowStrategy;
    }

    public boolean isFlowDegradeAllowed() {
        return "DEGRADE_TO_PROMPT".equalsIgnoreCase(flowStrategy == null ? "" : flowStrategy.trim());
    }
}
