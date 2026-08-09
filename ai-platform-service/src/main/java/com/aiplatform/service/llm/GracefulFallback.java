package com.aiplatform.service.llm;

import org.springframework.stereotype.Component;

@Component
public class GracefulFallback {

    public String unavailable(String intent, String reason) {
        return "{\"fallback\":true,\"intent\":\"" + escape(intent)
                + "\",\"message\":\"AI service is temporarily unavailable\",\"reason\":"
                + jsonString(reason) + "}";
    }

    private String jsonString(String value) {
        if (value == null) {
            return "null";
        }
        return "\"" + escape(value) + "\"";
    }

    private String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
    }
}
