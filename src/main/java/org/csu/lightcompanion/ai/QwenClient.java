package org.csu.lightcompanion.ai;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.csu.lightcompanion.config.AppProperties;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 通义千问（OpenAI 兼容协议）HTTP 客户端。
 * 调用失败/超时统一返回 null，由 LlmService 降级为本地模板，绝不阻塞主流程。
 */
@Slf4j
@Component
public class QwenClient {

    private final AppProperties props;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public QwenClient(AppProperties props, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    /**
     * 单轮对话。任何异常（网络、超时、解析）都返回 null，由调用方降级。
     */
    public String chat(String systemPrompt, String userPrompt) {
        try {
            String apiKey = props.getLlm().getApiKey();
            if (apiKey == null || apiKey.isBlank()) {
                log.debug("未配置 LLM API Key，跳过调用");
                return null;
            }
            Map<String, Object> body = Map.of(
                    "model", props.getLlm().getModel(),
                    "messages", List.of(
                            Map.of("role", "system", "content", systemPrompt),
                            Map.of("role", "user", "content", userPrompt)
                    ),
                    "temperature", 0.7,
                    "max_tokens", 300
            );
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(props.getLlm().getBaseUrl() + "/chat/completions"))
                    .timeout(Duration.ofSeconds(props.getLlm().getTimeoutSeconds()))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("LLM 调用失败: status={}, body={}", response.statusCode(), response.body());
                return null;
            }
            JsonNode root = objectMapper.readTree(response.body());
            return root.path("choices").path(0).path("message").path("content").asText(null);
        } catch (Exception e) {
            log.warn("LLM 调用异常，降级模板: {}", e.getMessage());
            return null;
        }
    }
}
