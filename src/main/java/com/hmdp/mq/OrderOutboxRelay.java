package com.hmdp.mq;

import cn.hutool.json.JSONUtil;
import com.hmdp.common.constant.RedisConstants;
import com.hmdp.config.RabbitMqConfig;
import com.hmdp.domain.dto.mq.SeckillOrderMessage;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 发件箱转发线程。
 *
 * Lua 把消息原子写进 Redis 列表后，由这里负责"寄出去"：
 * 取一条 → 发 RabbitMQ → 等 broker 确认 → 成功即从列表移除。
 * 发送失败就把消息放回列表，下一轮重试，直到成功为止。
 *
 * 这样即使 Java 进程在中途崩溃，消息仍然躺在 Redis 里，
 * 重启后接着发，最多重复投递（由 message_id 唯一索引挡住）。
 */
@Component
@Slf4j
public class OrderOutboxRelay {

    /** 连续失败到达这个次数，就把消息推进死信箱，避免毒消息卡住整条链路 */
    private static final int MAX_RETRY = 5;

    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private RabbitTemplate rabbitTemplate;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "seckill-outbox-relay");
        t.setDaemon(true);
        return t;
    });

    /** 连续失败计数；投递成功即清零 */
    private final AtomicInteger failures = new AtomicInteger();

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        executor.submit(this::loop);
        log.info("发件箱转发线程已启动");
    }

    private void loop() {
        while (!Thread.currentThread().isInterrupted()) {
            String json = null;
            try {
                // BRPOP：没有消息时阻塞 2 秒，不空转 CPU
                json = stringRedisTemplate.opsForList()
                        .rightPop(RedisConstants.SECKILL_OUTBOX_KEY, Duration.ofSeconds(2));
                if (json == null) {
                    continue;
                }
                SeckillOrderMessage msg = JSONUtil.toBean(json, SeckillOrderMessage.class);
                publish(msg);
                failures.set(0);
            } catch (Exception e) {
                if (json != null) {
                    requeue(json, e);
                } else {
                    log.error("读取发件箱失败，稍后重试", e);
                    sleep(1000);
                }
            }
        }
    }

    private void publish(SeckillOrderMessage msg) throws Exception {
        CorrelationData correlation = new CorrelationData(msg.getMessageId());
        rabbitTemplate.convertAndSend(
                RabbitMqConfig.ORDER_EXCHANGE,
                RabbitMqConfig.ORDER_CREATE_ROUTING,
                msg,
                message -> {
                    // 把 traceId 写进消息头，消费端可以接回同一条链路
                    if (msg.getTraceId() != null && !msg.getTraceId().isEmpty()) {
                        message.getMessageProperties().setHeader("X-Trace-Id", msg.getTraceId());
                    }
                    return message;
                },
                correlation);

        // 同步等 broker 确认：不确认就当失败，消息放回重试
        CorrelationData.Confirm confirm = correlation.getFuture().get(3, TimeUnit.SECONDS);
        if (!confirm.isAck()) {
            throw new IllegalStateException("broker 未确认: " + confirm.getReason());
        }
        log.info("发件箱投递成功: messageId={}, orderId={}", msg.getMessageId(), msg.getOrderId());
    }

    private void requeue(String json, Exception e) {
        int count = failures.incrementAndGet();
        if (count >= MAX_RETRY) {
            // 毒消息：转死信，人工排查，不能让整条队列瘫痪
            stringRedisTemplate.opsForList().leftPush(RedisConstants.SECKILL_OUTBOX_KEY + ":dead", json);
            failures.set(0);
            log.error("投递连续失败 {} 次，已转入死信箱", MAX_RETRY, e);
            return;
        }
        stringRedisTemplate.opsForList().leftPush(RedisConstants.SECKILL_OUTBOX_KEY, json);
        log.warn("投递失败，第 {} 次重试: {}", count, e.getMessage());
        sleep(1000L * count);
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @PreDestroy
    public void stop() {
        executor.shutdownNow();
    }
}