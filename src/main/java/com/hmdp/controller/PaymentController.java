package com.hmdp.controller;

import com.hmdp.common.Result;
import com.hmdp.domain.dto.PaymentCreateDTO;
import com.hmdp.service.IPaymentService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 支付。
 *
 * 前两个接口要登录；/payment/callback 是渠道调用的，
 * 没有用户 token，靠 X-Pay-Signature 验签（MvcConfig 里已放行）。
 */
@RestController
@RequestMapping("/payment")
public class PaymentController {

    @Resource
    private IPaymentService paymentService;

    /** 创建支付单，返回收银台地址 */
    @PostMapping
    public Result create(@Valid @RequestBody PaymentCreateDTO dto) {
        return Result.ok(paymentService.create(dto.getOrderId()));
    }

    /** 模拟收银台支付成功（演示用，真实环境由渠道回调触发） */
    @PostMapping("/{paymentNo}/mock-pay")
    public Result mockPay(@PathVariable("paymentNo") String paymentNo) {
        return Result.ok(paymentService.mockPay(paymentNo));
    }

    /** 渠道回调：验签 → 幂等 → 更新支付单 → 推进订单 */
    @PostMapping(value = "/callback", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Result callback(@RequestBody String rawBody,
                           @RequestHeader(value = "X-Pay-Signature", required = false) String signature) {
        paymentService.handleCallback(rawBody, signature);
        return Result.ok();
    }
}