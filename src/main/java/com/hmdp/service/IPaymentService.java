package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.domain.po.Payment;
import com.hmdp.domain.vo.PaymentVO;

/**
 * 支付业务。
 *
 * 三个动作对应真实支付的三个环节：
 * 1. create        下单后创建支付单，拿收银台地址
 * 2. mockPay       模拟用户在收银台完成支付（内部构造签名回调）
 * 3. handleCallback 渠道回调，验签、幂等、推进订单
 */
public interface IPaymentService extends IService<Payment> {

    /** 为订单创建支付单；同一订单已有待支付单时直接复用 */
    PaymentVO create(Long orderId);

    /** 模拟渠道侧支付成功，走与真实回调完全相同的处理逻辑 */
    PaymentVO mockPay(String paymentNo);

    /** 渠道回调：验签 → 幂等 → 更新支付单 → 推进订单 */
    void handleCallback(String rawBody, String signature);
}