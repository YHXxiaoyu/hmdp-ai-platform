package com.hmdp.mq;

import com.hmdp.config.RabbitMqConfig;
import com.hmdp.config.TraceIdFilter;
import com.hmdp.domain.dto.mq.SeckillOrderMessage;
import com.hmdp.service.IVoucherOrderService;
import com.rabbitmq.client.Channel;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 消费建单消息（order.create.queue）。
 *
 * ack 规则：
 * - 落库成功 → ack，并投递 15 分钟后的超时检查消息
 * - 重复消息（message_id 唯一索引冲突）→ ack，当成功处理
 * - 其他异常 → nack(requeue=false)，进 order.dlx.queue 人工排查
 */
@Component
@Slf4j
public class OrderCreateListener {

    public static final String TRACE_HEADER = "X-Trace-Id";

    @Resource
    private IVoucherOrderService orderService;
    @Resource
    private RabbitTemplate rabbitTemplate;

    @RabbitListener(queues = RabbitMqConfig.ORDER_CREATE_QUEUE)
    public void onCreate(SeckillOrderMessage msg,
                         Message raw,
                         Channel channel,
                         @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag,
                         @Header(name = TRACE_HEADER, required = false) String traceId) throws IOException {

        // 接回生产端的链路：后面所有日志都带同一个 traceId
        String previous = MDC.get(TraceIdFilter.MDC_KEY);
        MDC.put(TraceIdFilter.MDC_KEY,
                traceId != null && !traceId.isEmpty() ? traceId : TraceIdFilter.newTraceId());

        try {
            boolean created = orderService.createOrder(msg);
            if (created) {
                publishTimeoutCheck(msg);
            }
            channel.basicAck(deliveryTag, false);

        } catch (DuplicateKeyException e) {
            // message_id 唯一索引冲突：同一条消息被投递了两次，当成功处理
            log.info("重复的建单消息，直接确认: messageId={}, orderId={}",
                    msg.getMessageId(), msg.getOrderId());
            channel.basicAck(deliveryTag, false);

        } catch (Exception e) {
            log.error("建单失败，转入死信: messageId={}, orderId={}",
                    msg.getMessageId(), msg.getOrderId(), e);
            channel.basicNack(deliveryTag, false, false);

        } finally {
            if (previous == null) {
                MDC.remove(TraceIdFilter.MDC_KEY);
            } else {
                MDC.put(TraceIdFilter.MDC_KEY, previous);
            }
        }
    }

    /**
     * 订单落库后再排一条 15 分钟的超时检查。
     *
     * 这里做了降级：投递失败只记日志，不影响订单本身。
     * 万一这条消息丢了，OrderReconcileJob 每分钟会扫一遍
     * 「超过 15 分钟还没支付」的订单补取消，不会让库存永远回不来。
     */
    private void publishTimeoutCheck(SeckillOrderMessage msg) {
        try {
            CorrelationData correlation = new CorrelationData(msg.getMessageId());
            rabbitTemplate.convertAndSend(
                    RabbitMqConfig.ORDER_DELAY_EXCHANGE,
                    RabbitMqConfig.ORDER_DELAY_ROUTING,
                    msg,
                    message -> {
                        if (msg.getTraceId() != null && !msg.getTraceId().isEmpty()) {
                            message.getMessageProperties().setHeader(TRACE_HEADER, msg.getTraceId());
                        }
                        return message;
                    },
                    correlation);
            log.info("已投递超时检查消息: orderId={}", msg.getOrderId());
        } catch (Exception e) {
            log.error("投递超时检查消息失败，将由对账任务补偿: orderId={}", msg.getOrderId(), e);
        }
    }
}