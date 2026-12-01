package com.hmdp.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 拓扑声明。
 *
 * 声明式的好处：服务启动时自动创建交换机 / 队列 / 绑定，
 * 已存在且参数一致就跳过，不用手工去管理台点。
 *
 * 拓扑设计见 docs/data-design.md 第 5 节：
 *   ai.skill.exchange   Java → Python（AI 任务）
 *   ai.result.exchange  Python → Java（AI 结果）
 *   order.exchange      Java 内部（秒杀落库，Phase 4 接入）
 *   order.delay.exchange 延迟 15 分钟，未支付回补库存
 *   ai.dlx / order.dlx   死信队列，失败消息兜底
 */
@Configuration
@Slf4j
public class RabbitMqConfig {

    // ---------- AI 任务：Java 生产，Python 消费 ----------
    public static final String AI_SKILL_EXCHANGE = "ai.skill.exchange";
    public static final String AI_SKILL_QUEUE = "ai.skill.queue";
    public static final String AI_SKILL_ROUTING = "ai.skill.*";

    // ---------- AI 结果：Python 生产，Java 消费 ----------
    public static final String AI_RESULT_EXCHANGE = "ai.result.exchange";
    public static final String AI_RESULT_QUEUE = "ai.result.queue";
    public static final String AI_RESULT_ROUTING = "ai.result.*";

    // ---------- 秒杀订单（Phase 4 接入） ----------
    public static final String ORDER_EXCHANGE = "order.exchange";
    public static final String ORDER_CREATE_QUEUE = "order.create.queue";
    public static final String ORDER_CREATE_ROUTING = "order.create";
    public static final String ORDER_DELAY_QUEUE = "order.delay.queue";
    public static final String ORDER_DELAY_ROUTING = "order.delay";
    /** 15 分钟未支付视为超时 */
    public static final int ORDER_DELAY_TTL_MS = 15 * 60 * 1000;

    // ---------- 死信 ----------
    public static final String AI_DLX = "ai.dlx";
    public static final String AI_DLX_QUEUE = "ai.dlx.queue";
    public static final String AI_DEAD_ROUTING = "ai.dead";
    public static final String ORDER_DLX = "order.dlx";
    public static final String ORDER_DLX_QUEUE = "order.dlx.queue";
    public static final String ORDER_DEAD_ROUTING = "order.dead";
    public static final String ORDER_TIMEOUT_QUEUE = "order.timeout.queue";
    public static final String ORDER_DELAY_EXCHANGE = "order.delay.exchange";
    public static final String ORDER_TIMEOUT_ROUTING = "order.timeout";

    /** 延迟队列 TTL：默认 15 分钟；测试时可用 ORDER_DELAY_TTL_MS 压小（如 120000） */
    @Value("${order.delay-ttl-ms:900000}")
    private int delayTtlMs;

    // ==================== AI 任务 ====================

    @Bean
    public TopicExchange aiSkillExchange() {
        return new TopicExchange(AI_SKILL_EXCHANGE, true, false);
    }

    /**
     * 注意 durable=true + 死信参数：消费失败被 nack 后自动转到 ai.dlx.queue，
     * 而不是无限重投把队列堵死。
     */
    @Bean
    public Queue aiSkillQueue() {
        return QueueBuilder.durable(AI_SKILL_QUEUE)
                .deadLetterExchange(AI_DLX)
                .deadLetterRoutingKey(AI_DEAD_ROUTING)
                .build();
    }

    @Bean
    public Binding aiSkillBinding() {
        return BindingBuilder.bind(aiSkillQueue()).to(aiSkillExchange()).with(AI_SKILL_ROUTING);
    }

    // ==================== AI 结果 ====================

    @Bean
    public TopicExchange aiResultExchange() {
        return new TopicExchange(AI_RESULT_EXCHANGE, true, false);
    }

    @Bean
    public Queue aiResultQueue() {
        return QueueBuilder.durable(AI_RESULT_QUEUE)
                .deadLetterExchange(AI_DLX)
                .deadLetterRoutingKey(AI_DEAD_ROUTING)
                .build();
    }

    @Bean
    public Binding aiResultBinding() {
        return BindingBuilder.bind(aiResultQueue()).to(aiResultExchange()).with(AI_RESULT_ROUTING);
    }

    // ==================== 秒杀订单 ====================

    @Bean
    public DirectExchange orderExchange() {
        return new DirectExchange(ORDER_EXCHANGE, true, false);
    }

    @Bean
    public Queue orderCreateQueue() {
        return QueueBuilder.durable(ORDER_CREATE_QUEUE)
                .deadLetterExchange(ORDER_DLX)
                .deadLetterRoutingKey(ORDER_DEAD_ROUTING)
                .build();
    }

    @Bean
    public Binding orderCreateBinding() {
        return BindingBuilder.bind(orderCreateQueue()).to(orderExchange()).with(ORDER_CREATE_ROUTING);
    }

    // ==================== 超时队列 ====================

    @Bean
    public Queue orderTimeoutQueue() {
        return QueueBuilder.durable(ORDER_TIMEOUT_QUEUE)
                .deadLetterExchange(ORDER_DLX)
                .deadLetterRoutingKey(ORDER_DEAD_ROUTING)
                .build();
    }

    @Bean
    public Binding orderTimeoutBinding() {
        return BindingBuilder.bind(orderTimeoutQueue()).to(orderExchange()).with(ORDER_TIMEOUT_ROUTING);
    }

    // ==================== 延迟队列 ====================

    @Bean
    public DirectExchange orderDelayExchange() {
        return new DirectExchange(ORDER_DELAY_EXCHANGE, true, false);
    }

    /**
     * 延迟队列的三要素：
     * 1. x-message-ttl：消息在队列里躺满 TTL（默认 15 分钟）
     * 2. x-dead-letter-exchange：到期后转回订单交换机
     * 3. x-dead-letter-routing-key：转成 order.timeout，交给超时消费者
     * 消费端拿到消息后先查订单状态，已支付就跳过，未支付才回补库存。
     */
    @Bean
    public Queue orderDelayQueue() {
        return QueueBuilder.durable(ORDER_DELAY_QUEUE)
                .ttl(delayTtlMs)
                // 15 分钟后死信回订单交换机，但走 timeout 路由，
                // 不能走 create —— 否则超时消息会被当成新订单再建一遍
                .deadLetterExchange(ORDER_EXCHANGE)
                .deadLetterRoutingKey(ORDER_TIMEOUT_ROUTING)
                .build();
    }

    @Bean
    public Binding orderDelayBinding() {
        return BindingBuilder.bind(orderDelayQueue()).to(orderDelayExchange()).with(ORDER_DELAY_ROUTING);
    }

    // ==================== 死信队列 ====================

    @Bean
    public DirectExchange aiDlx() {
        return new DirectExchange(AI_DLX, true, false);
    }

    @Bean
    public Queue aiDlxQueue() {
        return QueueBuilder.durable(AI_DLX_QUEUE).build();
    }

    @Bean
    public Binding aiDlxBinding() {
        return BindingBuilder.bind(aiDlxQueue()).to(aiDlx()).with(AI_DEAD_ROUTING);
    }

    @Bean
    public DirectExchange orderDlx() {
        return new DirectExchange(ORDER_DLX, true, false);
    }

    @Bean
    public Queue orderDlxQueue() {
        return QueueBuilder.durable(ORDER_DLX_QUEUE).build();
    }

    @Bean
    public Binding orderDlxBinding() {
        return BindingBuilder.bind(orderDlxQueue()).to(orderDlx()).with(ORDER_DEAD_ROUTING);
    }

    // ==================== 模板与转换器 ====================

    /** 消息体按 JSON 序列化，Python 侧用 json.loads 就能解析，不依赖 Java 序列化格式 */
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    /**
     * 自定义 RabbitTemplate，打开生产端确认：
     * - confirm：broker 是否收到（exchange 存在、没写错）
     * - return：broker 收到了但路由不到任何队列（routing key 写错）
     * 这两种情况在日志里能立刻看到，不用等用户投诉"少了一单"。
     */
    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
                                         MessageConverter jsonMessageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter);
        template.setMandatory(true);

        template.setConfirmCallback((correlationData, ack, cause) -> {
            String id = correlationData == null ? "unknown" : correlationData.getId();
            if (ack) {
                log.debug("MQ 生产确认成功, id={}", id);
            } else {
                log.error("MQ 生产确认失败, id={}, cause={}", id, cause);
            }
        });
        template.setReturnsCallback(returned ->
                log.error("MQ 路由失败（没有队列接收）: exchange={}, routingKey={}, replyText={}",
                        returned.getExchange(), returned.getRoutingKey(), returned.getReplyText()));
        return template;
    }
}