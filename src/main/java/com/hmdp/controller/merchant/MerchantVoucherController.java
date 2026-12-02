package com.hmdp.controller.merchant;

import com.hmdp.common.Result;
import com.hmdp.domain.po.Voucher;
import com.hmdp.service.IVoucherService;
import com.hmdp.utils.MerchantGuard;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家侧：券管理。
 * 路径里都带 shopId，进来第一件事就是校验这家店是不是我的。
 */
@RestController
@RequestMapping("/merchant/voucher")
public class MerchantVoucherController {

    @Resource
    private MerchantGuard merchantGuard;

    @Resource
    private IVoucherService voucherService;

    /** 我店铺的券列表 */
    @GetMapping("/{shopId}")
    public Result list(@PathVariable("shopId") Long shopId) {
        merchantGuard.requireOwnShop(shopId);
        return voucherService.queryAllVoucherOfShop(shopId);
    }

    /** 发布普通券 */
    @PostMapping("/{shopId}")
    public Result create(@PathVariable("shopId") Long shopId, @RequestBody Voucher voucher) {
        merchantGuard.requireOwnShop(shopId);
        voucher.setShopId(shopId);
        return voucherService.createVoucher(voucher);
    }

    /** 发布秒杀券：库存同时写 MySQL 和 Redis */
    @PostMapping("/{shopId}/seckill")
    public Result createSeckill(@PathVariable("shopId") Long shopId, @RequestBody Voucher voucher) {
        merchantGuard.requireOwnShop(shopId);
        voucher.setShopId(shopId);
        return voucherService.createSeckillVoucher(voucher);
    }

    /** 上架 / 下架：status=1 上架，status=2 下架 */
    @PutMapping("/{shopId}/{voucherId}/status")
    public Result changeStatus(@PathVariable("shopId") Long shopId,
                               @PathVariable("voucherId") Long voucherId,
                               @RequestParam("status") Integer status) {
        merchantGuard.requireOwnShop(shopId);
        return voucherService.changeStatus(shopId, voucherId, status);
    }
}