package com.aiplatform.service.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.aiplatform.service.agent.AgentRunner;
import com.aiplatform.service.llm.GracefulFallback;
import com.aiplatform.service.model.AiTaskRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/ai")
public class AiExecuteController {
    private static final Logger log = LoggerFactory.getLogger(AiExecuteController.class);
    private final AgentRunner agentRunner;
    private final ObjectMapper objectMapper;
    private final GracefulFallback fallback;

    public AiExecuteController(AgentRunner agentRunner, ObjectMapper objectMapper, GracefulFallback fallback) {
        this.agentRunner = agentRunner;
        this.objectMapper = objectMapper;
        this.fallback = fallback;
    }

    @PostMapping("/execute")
    public ResponseEntity<Map<String, Object>> execute(@RequestBody AiTaskRequest request) {
        try {
            String payload = agentRunner.execute(request);
            @SuppressWarnings("unchecked")
            Map<String, Object> body = objectMapper.readValue(payload, Map.class);
            return ResponseEntity.ok(body);
        } catch (Exception e) {
            log.warn("AI execute failed, intent={}: {}", request.getIntent(), e.toString());
            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> body = objectMapper.readValue(
                        fallback.unavailable(request.getIntent(), e.getMessage()), Map.class);
                return ResponseEntity.ok(body);
            } catch (Exception serializationError) {
                return ResponseEntity.ok(Map.of("fallback", true,
                        "intent", request.getIntent() == null ? "" : request.getIntent(),
                        "message", "AI service is temporarily unavailable"));
            }
        }
    }
}
