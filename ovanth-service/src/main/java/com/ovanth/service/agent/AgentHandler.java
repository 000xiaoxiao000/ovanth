package com.ovanth.service.agent;

import com.ovanth.service.model.AiTaskRequest;

public interface AgentHandler {

    String handle(AiTaskRequest request) throws Exception;
}
