package com.hmdp.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 支付单。
 *
 * 为什么要单独一张表，而不是直接改订单状态：
 * 1. 订单是一笔交易，支付单是一次支付尝试，两者生命周期不同
 *    （先创建、超时关闭、再重新创建都是正常的）
 * 2. 支付要记渠道流水号、支付时间、回调报文，这些不属于订单
 * 3. 对账时按支付单对渠道账单，粒度才对得上
 *
 * 支付成功以渠道回调为准，前端点一下不算数。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("tb_payment")
public class Payment implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 待支付 */
    public static final String STATUS_PENDING = "pending";
    /** 已支付 */
    public static final String STATUS_PAID = "paid";
    /** 已关闭：订单取消或支付单超时，不再接受回调 */
    public static final String STATUS_CLOSED = "closed";
    /** 已退款：订单退款成功后，支付单同步标记 */
    public static final String STATUS_REFUNDED = "refunded";

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 支付单号，数据库唯一，渠道和用户都看这个 */
    private String paymentNo;

    /** 关联订单 tb_voucher_order.id */
    private Long orderId;

    /** 归属用户 */
    private Long userId;

    /** 支付金额，单位：分（和 tb_voucher.pay_value 一致） */
    private Long amount;

    /** 渠道：mock / wechat / alipay */
    private String channel;

    /** pending / paid / closed / refunded */
    private String status;

    /** 渠道流水号，回调里带回来，对账用 */
    private String providerTradeNo;

    private LocalDateTime payTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}