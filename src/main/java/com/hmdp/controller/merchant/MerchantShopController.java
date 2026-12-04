package com.hmdp.controller.merchant;

import com.hmdp.common.Result;
import com.hmdp.domain.po.Shop;
import com.hmdp.service.IShopAnalysisService;
import com.hmdp.service.IShopBookingService;
import com.hmdp.service.IShopReplyService;
import com.hmdp.service.IShopService;
import com.hmdp.service.IShopStatsService;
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

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 商家侧：店铺管理 + 经营看板 + AI 经营分析。
 */
@RestController
@RequestMapping("/merchant/shop")
public class MerchantShopController {

    @Resource
    private MerchantGuard merchantGuard;

    @Resource
    private IShopService shopService;

    @Resource
    private IShopBookingService bookingService;

    @Resource
    private IShopReplyService replyService;

    @Resource
    private IVoucherService voucherService;

    @Resource
    private IShopAnalysisService analysisService;

    @Resource
    private IShopStatsService statsService;

    /** 我经营的店铺列表（包含停业的） */
    @GetMapping("/mine")
    public Result mine() {
        return Result.ok(merchantGuard.myShops());
    }

    /**
     * 开店：谁调接口，谁就是老板。
     */
    @PostMapping
    public Result create(@RequestBody Shop shop) {
        shop.setId(null);
        shop.setOwnerId(merchantGuard.currentUserId());
        return shopService.createShop(shop);
    }

    /** 修改店铺资料 */
    @PutMapping("/{shopId}")
    public Result update(@PathVariable("shopId") Long shopId, @RequestBody Shop shop) {
        merchantGuard.requireOwnShop(shopId);
        shop.setId(shopId);
        // 归属、状态、销量、评分都由系统维护，不允许商家在资料里顺手改掉
        shop.setOwnerId(null);
        shop.setStatus(null);
        shop.setSold(null);
        shop.setComments(null);
        shop.setScore(null);
        return shopService.update(shop);
    }

    /** 营业 / 停业：status=1 营业，status=2 停业 */
    @PutMapping("/{shopId}/status")
    public Result changeStatus(@PathVariable("shopId") Long shopId,
                               @RequestParam("status") Integer status) {
        merchantGuard.requireOwnShop(shopId);
        return shopService.changeStatus(shopId, status);
    }

    /**
     * 经营看板：老板每天最关心的四个数。
     */
    @GetMapping("/{shopId}/stats")
    public Result stats(@PathVariable("shopId") Long shopId) {
        merchantGuard.requireOwnShop(shopId);

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("todayBookings", bookingService.countToday(shopId));
        stats.put("pendingBookings", bookingService.countPending(shopId));
        stats.put("pendingReplies", replyService.countPending(shopId));
        stats.put("activeVouchers", voucherService.countActive(shopId));
        return Result.ok(stats);
    }

    /**
     * 数据分析：核心指标 + 营业额趋势 + 热销券榜。
     * days=1 今日 / 7 近七天 / 30 近三十天。
     */
    @GetMapping("/{shopId}/stats/dashboard")
    public Result dashboard(@PathVariable("shopId") Long shopId,
                            @RequestParam(value = "days", defaultValue = "7") Integer days) {
        merchantGuard.requireOwnShop(shopId);
        return statsService.dashboard(shopId, days);
    }

    /**
     * AI 经营分析：Java 汇总数据，Python 调模型生成诊断。
     * 模型不可用时返回降级文案，不阻塞商家使用。
     */
    @GetMapping("/{shopId}/analysis")
    public Result analysis(@PathVariable("shopId") Long shopId) {
        merchantGuard.requireOwnShop(shopId);
        return analysisService.analyze(shopId);
    }
}