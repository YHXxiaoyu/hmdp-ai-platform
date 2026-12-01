package com.hmdp.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmdp.common.exception.AiServiceException;
import io.netty.channel.ChannelOption;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;
import reactor.netty.http.client.HttpClient;
import com.hmdp.config.TraceIdFilter;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 调用 Python AI 服务的 HTTP 客户端。
 */
@Slf4j
@Component
public class AgentClient {

    /** 告诉 WebClient 把响应解码成 ServerSentEvent，且 data 是字符串。
     *  用 ServerSentEvent.class 会丢泛型，data 退化成 Object。 */
    private static final ParameterizedTypeReference<ServerSentEvent<String>> SSE_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {
            };

    /** 读历史这类同步调用不能沿用流式的 120 秒，否则会把 Tomcat 线程占死 */
    private static final Duration SYNC_TIMEOUT = Duration.ofSeconds(10);

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final String internalToken;

    public AgentClient(WebClient.Builder builder,
                       ObjectMapper objectMapper,
                       @Value("${agent.base-url}") String baseUrl,
                       @Value("${agent.connect-timeout:5s}") Duration connectTimeout,
                       @Value("${agent.response-timeout:120s}") Duration responseTimeout,
                       @Value("${internal.token}") String internalToken) {

        // 超时必须在底层 HttpClient 上设，WebClient.Builder 不直接提供
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) connectTimeout.toMillis())
                .responseTimeout(responseTimeout);

        // WebClient.Builder 是 prototype 作用域，改它不会影响别处的 Bean
        this.webClient = builder
                .baseUrl(baseUrl)
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
        this.objectMapper = objectMapper;
        this.internalToken = internalToken;
    }
    /**
     * 取当前请求的 traceId 传给下游。
     * 必须在调用线程里取——进了 Reactor 线程 MDC 就没了，
     * 所以 chatStream 是在方法入口取好再塞进 header 的。
     */
    private String traceHeader() {
        String traceId = TraceIdFilter.currentTraceId();
        return traceId != null ? traceId : TraceIdFilter.newTraceId();
    }

    /** GET /health，超时 5 秒 */
    public Map<String, Object> health() {
        return webClient.get()
                .uri("/health")
                .header(TraceIdFilter.HEADER, traceHeader())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(MAP_TYPE)
                .block(Duration.ofSeconds(5));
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
                    .header(TraceIdFilter.HEADER, traceHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(MAP_TYPE)
                    .block(Duration.ofSeconds(90));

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

    /**
     * 流式对话。返回的 Flux 是惰性的——不订阅就不会真正发请求。
     *
     * Python 侧用 FastAPI 的 ServerSentEvent 推流，字符串 data 会被 JSON 编码
     * （线上长这样：data: "\u7089"），这里解码成普通文本再重新包装，
     * 前端拿到的就是干净的增量文本，不用自己 JSON.parse。
     */
    public Flux<ServerSentEvent<String>> chatStream(String threadId, String message, Long shopId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("threadId", threadId);
        body.put("message", message);
        if (shopId != null) {
            body.put("shopId", shopId);
        }

        return webClient.post()
                .uri("/internal/v1/agent/chat")
                .header("X-Internal-Token", internalToken)
                .header(TraceIdFilter.HEADER, traceHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .bodyValue(body)
                .retrieve()
                .bodyToFlux(SSE_TYPE)
                .map(this::decodeData)
                .onErrorResume(ex -> {
                    // 异常是订阅时才炸的，不接住前端只会看到连接被掐断
                    log.error("调用 AI 对话失败, threadId={}", threadId, ex);
                    return Flux.just(ServerSentEvent.<String>builder("AI 服务暂时不可用，请稍后再试")
                            .event("error")
                            .build());
                });
    }

    /** 读取会话历史，同步返回 */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> chatHistory(String threadId) {
        try {
            Map<String, Object> resp = webClient.get()
                    .uri("/internal/v1/agent/threads/{id}/messages", threadId)
                    .header("X-Internal-Token", internalToken)
                    .header(TraceIdFilter.HEADER, traceHeader())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .bodyToMono(MAP_TYPE)
                    .block(SYNC_TIMEOUT);

            if (resp == null) {
                throw new AiServiceException("AI 服务无响应");
            }
            if (!Boolean.TRUE.equals(resp.get("success"))) {
                throw new AiServiceException(String.valueOf(resp.get("errorMsg")));
            }
            return (List<Map<String, Object>>) resp.get("data");
        } catch (AiServiceException e) {
            throw e;
        } catch (WebClientResponseException e) {
            throw new AiServiceException("AI 服务返回错误: " + e.getStatusCode().value());
        } catch (Exception e) {
            throw new AiServiceException("AI 服务不可用: " + e.getMessage());
        }
    }

    /** 把 Python 的 JSON 编码 data 还原成普通文本；解析失败就原样转发 */
    private ServerSentEvent<String> decodeData(ServerSentEvent<String> event) {
        String data = event.data();
        if (data == null || data.isEmpty()) {
            return event;
        }
        String text = data;
        if (data.length() >= 2 && data.charAt(0) == '"' && data.charAt(data.length() - 1) == '"') {
            try {
                text = objectMapper.readValue(data, String.class);
            } catch (Exception ignored) {
                // 一个 token 解析失败不该破坏整条流
            }
        }
        return ServerSentEvent.<String>builder(text).event(event.event()).build();
    }
}