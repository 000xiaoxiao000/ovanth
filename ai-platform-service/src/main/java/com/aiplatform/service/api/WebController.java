package com.aiplatform.service.api;

import com.aiplatform.service.config.PlatformProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
public class WebController {

    private final PlatformProperties platformProperties;

    public WebController(PlatformProperties platformProperties) {
        this.platformProperties = platformProperties;
    }

    @GetMapping({"/", "/console"})
    public Map<String, Object> home() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "ai-platform");
        body.put("status", "backend-only");
        body.put("frontendUrl", platformProperties.getFrontendUrl());
        body.put("apiBase", "/api");
        return body;
    }
}
