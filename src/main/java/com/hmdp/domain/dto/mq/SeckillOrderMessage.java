package com.hmdp.domain.dto.mq;

import lombok.Data;

import java.io.Serializable;

/**
 * 秒杀下单消息。
 *
 * 字段类型保持 Long/字符串，Lua 那边传的都是字符串，
 * Jackson / Hutool 会自动转换，避免 cjson 的浮点精度问题。
 */
@Data
public class SeckillOrderMessage implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 消息唯一 id，消费幂等用 */
    private String messageId;

    private Long orderId;
    private Long userId;
    private Long voucherId;
    private Long createTime;

    /** 链路追踪，投递时写进消息头 */
    private String traceId;
}