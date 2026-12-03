package com.hmdp.domain.vo;

import com.hmdp.domain.po.Payment;

import java.time.LocalDateTime;

/**
 * 支付单出参。
 *
 * prepayUrl 是收银台地址：mock 渠道给一个占位路径，
 * 真实渠道会返回微信/支付宝的预支付链接，前端直接跳转。
 */
public record PaymentVO(
        String paymentNo,
        Long orderId,
        Long amount,
        String channel,
        String status,
        String prepayUrl,
        LocalDateTime payTime
) {

    public static PaymentVO from(Payment payment, String prepayUrl) {
        return new PaymentVO(
                payment.getPaymentNo(),
                payment.getOrderId(),
                payment.getAmount(),
                payment.getChannel(),
                payment.getStatus(),
                prepayUrl,
                payment.getPayTime());
    }
}