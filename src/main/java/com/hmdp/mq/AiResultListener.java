package com.hmdp.mq;

import cn.hutool.json.JSONUtil;
import com.hmdp.config.RabbitMqConfig;
import com.hmdp.domain.dto.mq.AiResultMessage;
import com.hmdp.service.IAiTaskService;
import com.rabbitmq.client.Channel;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 消费 Python 回传的 AI 结果（ai.result.queue）。
 *
 * 手动 ack 规则和秒杀消费者一致：
 * - 业务处理成功才 basicAck
 * - 失败 basicNack(requeue=false)，进 ai.dlx.queue
 */
@Component
@Slf4j
public class AiResultListener {

    /** 最近一条结果，供探针接口回读 */
    private final AtomicReference<AiResultMessage> lastResult = new AtomicReference<>();

    @Resource
    private IAiTaskService aiTaskService;

    @RabbitListener(queues = RabbitMqConfig.AI_RESULT_QUEUE)
    public void onResult(AiResultMessage message, Message raw, Channel channel,
                         @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) throws IOException {
        try {
            log.info("收到 AI 结果: messageId={}, taskId={}, skillCode={}, status={}, latencyMs={}",
                    message.getMessageId(), message.getTaskId(), message.getSkillCode(),
                    message.getStatus(), message.getLatencyMs());

            // 有 taskId 说明是异步任务，需要回写业务状态
            if (message.getTaskId() != null) {
                String resultText = message.getContent() != null
                        ? JSONUtil.toJsonStr(message.getContent())
                        : message.getText();
                aiTaskService.complete(message.getTaskId(), message.getStatus(), resultText, message.getError());
            }

            lastResult.set(message);
            channel.basicAck(deliveryTag, false);
        } catch (Exception e) {
            log.error("处理 AI 结果失败, messageId={}", message == null ? null : message.getMessageId(), e);
            channel.basicNack(deliveryTag, false, false);
        }
    }

    public AiResultMessage getLastResult() {
        return lastResult.get();
    }
}