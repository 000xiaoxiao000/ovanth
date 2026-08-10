package com.ovanth.service.platform.web;

import com.ovanth.service.platform.security.ConsoleTokenInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * MVC 装配（设计 §8.4）：Console 鉴权拦截器作用于 {@code /api/console/**}。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final ConsoleTokenInterceptor consoleTokenInterceptor;

    public WebMvcConfig(ConsoleTokenInterceptor consoleTokenInterceptor) {
        this.consoleTokenInterceptor = consoleTokenInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(consoleTokenInterceptor)
                .addPathPatterns("/api/console/**");
    }
}
