package com.hmdp.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.Map;

/**
 * 调用 Python AI 服务的 HTTP 客户端。
 *
 * Phase 1 只做健康检查；Phase 3 的 SSE 对话也走这里。
 */
@Component
public class AgentClient {

    private final WebClient webClient;

    public AgentClient(WebClient.Builder builder,
                       @Value("${agent.base-url}") String baseUrl) {
        this.webClient = builder.baseUrl(baseUrl).build();
    }

    /** GET /health，超时 5 秒，连不上就抛异常交给调用方处理 */
    public Map<String, Object> health() {
        return webClient.get()
                .uri("/health")
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .timeout(Duration.ofSeconds(5))
                .block();
    }
}