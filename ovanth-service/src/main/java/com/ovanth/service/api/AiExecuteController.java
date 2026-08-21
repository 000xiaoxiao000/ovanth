package com.ovanth.service.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ovanth.service.agent.AgentRunner;
import com.ovanth.service.llm.GracefulFallback;
import com.ovanth.service.model.AiTaskRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 执行 API（保持既有行为）。响应为模型产出的动态 JSON（JsonNode），
 * 非固定 DTO，故直接透传而非手拼 Map。
 */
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
    public ResponseEntity<JsonNode> execute(@RequestBody AiTaskRequest request,
                                           @RequestHeader(value = "X-Application-Token", required = false) String token) {
        try {
            String payload = agentRunner.execute(request, token);
            return ResponseEntity.ok(objectMapper.readTree(payload));
        } catch (Exception e) {
            log.warn("AI execute failed, intent={}: {}", request.getIntent(), e.toString());
            try {
                return ResponseEntity.ok(objectMapper.readTree(
                        fallback.unavailable(request.getIntent(), e.getMessage())));
            } catch (Exception serializationError) {
                return ResponseEntity.ok(objectMapper.createObjectNode()
                        .put("fallback", true)
                        .put("intent", request.getIntent() == null ? "" : request.getIntent())
                        .put("message", "AI service is temporarily unavailable"));
            }
        }
    }
}
