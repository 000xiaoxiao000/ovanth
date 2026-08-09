package com.aiplatform.service.model;

public class AiTaskResponse {

    private final String taskId;

    public AiTaskResponse(String taskId) {
        this.taskId = taskId;
    }

    public String getTaskId() {
        return taskId;
    }
}
