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
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 消费超时检查消息（order.timeout.queue）。
 *
 * 消息来自延迟队列：下单 15 分钟后由 RabbitMQ 作为死信转发过来。
 * 这里只做一件事——订单还是"未支付"就取消并回补库存。
 */
@Component
@Slf4j
public class OrderTimeoutListener {

    @Resource
    private IVoucherOrderService orderService;

    @RabbitListener(queues = RabbitMqConfig.ORDER_TIMEOUT_QUEUE)
    public void onTimeout(SeckillOrderMessage msg,
                          Message raw,
                          Channel channel,
                          @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag,
                          @Header(name = OrderCreateListener.TRACE_HEADER, required = false) String traceId)
            throws IOException {

        String previous = MDC.get(TraceIdFilter.MDC_KEY);
        MDC.put(TraceIdFilter.MDC_KEY,
                traceId != null && !traceId.isEmpty() ? traceId : TraceIdFilter.newTraceId());

        try {
            boolean cancelled = orderService.cancelIfUnpaid(msg.getOrderId());
            if (cancelled) {
                log.info("超时未支付，订单已取消: orderId={}, voucherId={}",
                        msg.getOrderId(), msg.getVoucherId());
            } else {
                // 已支付或已取消：正常情况，重复的超时消息也会走到这里
                log.info("订单无需取消（已支付或已取消）: orderId={}", msg.getOrderId());
            }
            channel.basicAck(deliveryTag, false);

        } catch (Exception e) {
            log.error("超时处理失败，转入死信: orderId={}", msg.getOrderId(), e);
            channel.basicNack(deliveryTag, false, false);

        } finally {
            if (previous == null) {
                MDC.remove(TraceIdFilter.MDC_KEY);
            } else {
                MDC.put(TraceIdFilter.MDC_KEY, previous);
            }
        }
    }
}