package com.aiplatform.service.agent;

import com.aiplatform.service.model.AiTaskRequest;

public interface AgentHandler {

    String handle(AiTaskRequest request) throws Exception;
}
