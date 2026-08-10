package com.ovanth.service.api;

import com.ovanth.service.config.PlatformProperties;
import com.ovanth.service.platform.dto.HomeResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class WebController {

    private final PlatformProperties platformProperties;

    public WebController(PlatformProperties platformProperties) {
        this.platformProperties = platformProperties;
    }

    @GetMapping({"/", "/console"})
    public HomeResponse home() {
        return new HomeResponse("ovanth", "backend-only", platformProperties.getFrontendUrl(), "/api");
    }
}
