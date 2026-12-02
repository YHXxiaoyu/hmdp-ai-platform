package com.hmdp.controller.internal;

import com.hmdp.client.AgentClient;
import com.hmdp.config.RabbitMqConfig;
import com.hmdp.common.Result;
import com.hmdp.domain.dto.mq.AiResultMessage;
import com.hmdp.mq.AiResultListener;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.hmdp.config.TraceIdFilter;
import org.slf4j.MDC;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 内部运维 / 联调接口：
 * 1. Java → Python 健康检查
 * 2. Java → MQ → Python → MQ → Java 的探针往返
 */
@RestController
@RequestMapping("/internal/v1")
@Slf4j
public class InternalOpsController {

    @Resource
    private RabbitTemplate rabbitTemplate;

    @Resource
    private AgentClient agentClient;

    @Resource
    private AiResultListener aiResultListener;

    @Resource
    private com.hmdp.utils.TwoLevelCache twoLevelCache;
    /** 调用 Python 的 /health，验证 Java → Python 方向通 */
    @GetMapping("/agent/health")
    public Result agentHealth() {
        try {
            return Result.ok(agentClient.health());
        } catch (Exception e) {
            log.warn("调用 Python /health 失败: {}", e.getMessage());
            return Result.fail("AI 服务不可用: " + e.getMessage());
        }
    }

    /** 发一条探针消息，Python 收到后回传 ai.result.*，用来验证 MQ 双向通 */
    @PostMapping("/mq/probe")
    public Result mqProbe(@RequestParam(value = "content", defaultValue = "hello-hmdp") String content) {
        String messageId = UUID.randomUUID().toString();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("messageId", messageId);
        payload.put("skillCode", "probe");
        payload.put("params", Map.of("content", content));


        String traceId = MDC.get(TraceIdFilter.MDC_KEY);
        payload.put("traceId", traceId);

        rabbitTemplate.convertAndSend(RabbitMqConfig.AI_SKILL_EXCHANGE, "ai.skill.probe", payload,
                message -> {
                    if (traceId != null && !traceId.isEmpty()) {
                        message.getMessageProperties().setHeader(TraceIdFilter.HEADER, traceId);
                    }
                    return message;
                },
                new CorrelationData(messageId));

        log.info("已发送探针消息, messageId={}, content={}", messageId, content);
        return Result.ok(Map.of("messageId", messageId));
    }

    /** 查看最近一条回传结果，确认 Python 确实消费并回复了 */
    @GetMapping("/mq/last-result")
    public Result lastResult() {
        AiResultMessage last = aiResultListener.getLastResult();
        return last == null ? Result.fail("还没有收到任何 AI 结果") : Result.ok(last);
    }

    /** 查看 L1 缓存命中率（验收两级缓存用） */
    @GetMapping("/cache/stats")
    public Result cacheStats() {
        return Result.ok(twoLevelCache.stats());
    }
}