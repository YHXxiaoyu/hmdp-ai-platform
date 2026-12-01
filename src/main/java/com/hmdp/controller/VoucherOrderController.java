package com.hmdp.controller;

import com.hmdp.common.Result;
import com.hmdp.common.context.UserHolder;
import com.hmdp.domain.dto.UserDTO;
import com.hmdp.domain.po.VoucherOrder;
import com.hmdp.service.IVoucherOrderService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/voucher-order")
@Slf4j
public class VoucherOrderController {

    @Resource
    private IVoucherOrderService voucherOrderService;

    /** 秒杀：只扣 Redis 库存并返回订单号，落库由 MQ 异步完成 */
    @PostMapping("seckill/{id}")
    public Result seckillVoucher(@PathVariable("id") Long voucherId) {
        return voucherOrderService.seckillVoucher(voucherId);
    }

    /**
     * 支付（演示状态机用）。
     * 真实业务应该接支付回调，这里为了能演示「支付后超时任务不生效」简化成直接改状态。
     */
    @PostMapping("pay/{orderId}")
    public Result pay(@PathVariable("orderId") Long orderId) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return Result.fail("请先登录");
        }
        boolean ok = voucherOrderService.payOrder(orderId, user.getId());
        return ok ? Result.ok() : Result.fail("订单不存在或状态不允许支付");
    }

    /** 查订单详情（只能查自己的） */
    @GetMapping("{orderId}")
    public Result detail(@PathVariable("orderId") Long orderId) {
        UserDTO user = UserHolder.getUser();
        VoucherOrder order = voucherOrderService.getById(orderId);
        if (order == null) {
            return Result.fail("订单不存在");
        }
        if (user == null || !order.getUserId().equals(user.getId())) {
            return Result.fail("无权查看该订单");
        }
        return Result.ok(order);
    }
}