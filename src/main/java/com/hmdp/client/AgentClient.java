package com.hmdp.client;

import com.hmdp.common.exception.AiServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 调用 Python AI 服务的 HTTP 客户端。
 * Phase 3 的 SSE 对话也会走这里。
 */
@Component
public class AgentClient {

    private final WebClient webClient;
    private final String internalToken;

    public AgentClient(WebClient.Builder builder,
                       @Value("${agent.base-url}") String baseUrl,
                       @Value("${internal.token}") String internalToken) {
        this.webClient = builder.baseUrl(baseUrl).build();
        this.internalToken = internalToken;
    }

    /** GET /health，超时 5 秒 */
    public Map<String, Object> health() {
        return webClient.get()
                .uri("/health")
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .timeout(Duration.ofSeconds(5))
                .block();
    }

    /**
     * 同步执行技能，返回 Python 的 data 部分。
     * 超时给 90 秒：Python 内部可能重试两次模型调用。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> runSkill(String skillCode, Map<String, Object> params) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("skillCode", skillCode);
        body.put("params", params);

        try {
            Map<String, Object> resp = webClient.post()
                    .uri("/internal/v1/skill/run")
                    .header("X-Internal-Token", internalToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                    .timeout(Duration.ofSeconds(90))
                    .block();

            if (resp == null) {
                throw new AiServiceException("AI 服务无响应");
            }
            if (!Boolean.TRUE.equals(resp.get("success"))) {
                throw new AiServiceException(String.valueOf(resp.get("errorMsg")));
            }
            return (Map<String, Object>) resp.get("data");
        } catch (AiServiceException e) {
            throw e;
        } catch (WebClientResponseException e) {
            throw new AiServiceException("AI 服务返回错误: " + e.getStatusCode().value());
        } catch (Exception e) {
            throw new AiServiceException("AI 服务不可用: " + e.getMessage());
        }
    }
}