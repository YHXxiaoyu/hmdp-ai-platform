package com.hmdp.controller.merchant;

import com.hmdp.common.Result;
import com.hmdp.service.IShopBookingService;
import com.hmdp.utils.MerchantGuard;
import jakarta.annotation.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 商家侧：预约管理。
 */
@RestController
@RequestMapping("/merchant/booking")
public class MerchantBookingController {

    @Resource
    private MerchantGuard merchantGuard;

    @Resource
    private IShopBookingService bookingService;

    /** 本店预约列表：可按 date=2026-12-03、status=0 筛选 */
    @GetMapping("/{shopId}")
    public Result list(@PathVariable("shopId") Long shopId,
                       @RequestParam(value = "date", required = false)
                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                       @RequestParam(value = "status", required = false) Integer status,
                       @RequestParam(value = "current", defaultValue = "1") Integer current) {
        merchantGuard.requireOwnShop(shopId);
        return bookingService.listByShop(shopId, date, status, current);
    }

    /** 改状态：1 确认，2 完成，4 拒绝 */
    @PutMapping("/{shopId}/{bookingId}/status")
    public Result changeStatus(@PathVariable("shopId") Long shopId,
                               @PathVariable("bookingId") Long bookingId,
                               @RequestParam("status") Integer status) {
        merchantGuard.requireOwnShop(shopId);
        return bookingService.updateStatus(shopId, bookingId, status);
    }
}