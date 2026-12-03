package com.hmdp.controller.merchant;

import com.hmdp.common.Result;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.utils.MerchantGuard;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家侧：订单核销与退款处理。
 *
 * 所有接口先过 MerchantGuard：当前登录用户必须是该店铺的 owner_id，
 * 否则 403。订单属于哪家店，由它买的券的 shop_id 决定。
 */
@RestController
@RequestMapping("/merchant/order")
public class MerchantOrderController {

    @Resource
    private MerchantGuard merchantGuard;

    @Resource
    private IVoucherOrderService orderService;

    /** 本店订单列表：status=2 待核销，status=5 退款中 */
    @GetMapping("/{shopId}")
    public Result list(@PathVariable("shopId") Long shopId,
                       @RequestParam(value = "status", required = false) Integer status,
                       @RequestParam(value = "current", defaultValue = "1") Integer current) {
        merchantGuard.requireOwnShop(shopId);
        return orderService.shopOrders(shopId, status, current);
    }

    /** 核销：订单 2→3，记录核销时间并通知用户 */
    @PutMapping("/{shopId}/{orderId}/redeem")
    public Result redeem(@PathVariable("shopId") Long shopId,
                         @PathVariable("orderId") Long orderId) {
        merchantGuard.requireOwnShop(shopId);
        return orderService.redeem(shopId, orderId);
    }

    /** 同意退款：订单 5→6，回补库存 */
    @PutMapping("/{shopId}/{orderId}/refund/approve")
    public Result approveRefund(@PathVariable("shopId") Long shopId,
                                @PathVariable("orderId") Long orderId) {
        merchantGuard.requireOwnShop(shopId);
        return orderService.approveRefund(shopId, orderId);
    }

    /** 拒绝退款：订单 5→2，订单恢复可用 */
    @PutMapping("/{shopId}/{orderId}/refund/reject")
    public Result rejectRefund(@PathVariable("shopId") Long shopId,
                               @PathVariable("orderId") Long orderId) {
        merchantGuard.requireOwnShop(shopId);
        return orderService.rejectRefund(shopId, orderId);
    }
}