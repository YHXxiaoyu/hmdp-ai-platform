package com.hmdp.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmdp.client.AgentClient;
import com.hmdp.common.Result;
import com.hmdp.common.exception.AiServiceException;
import com.hmdp.common.exception.BizException;
import com.hmdp.common.exception.ErrorCode;
import com.hmdp.domain.po.BlogComments;
import com.hmdp.domain.po.Shop;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.IShopAnalysisService;
import com.hmdp.service.IShopBookingService;
import com.hmdp.service.IShopReplyService;
import com.hmdp.service.IShopService;
import com.hmdp.service.IVoucherService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 经营分析。
 *
 * 分工：
 * - Java 只负责「取数」：看板数字、订单统计、最近评价
 * - Python 负责「理解」：拼 Prompt、调模型、校验输出
 * - 模型不可用时 Java 用模板降级，商家页不能因为 AI 挂了就打不开
 */
@Service
@Slf4j
public class ShopAnalysisServiceImpl implements IShopAnalysisService {

    /** 最多把 20 条评价喂给模型，太多会挤爆上下文 */
    private static final int MAX_COMMENTS = 20;

    @Resource
    private IShopService shopService;
    @Resource
    private IShopBookingService bookingService;
    @Resource
    private IShopReplyService replyService;
    @Resource
    private IVoucherService voucherService;
    @Resource
    private VoucherOrderMapper orderMapper;
    @Resource
    private AgentClient agentClient;
    @Resource
    private ObjectMapper objectMapper;

    @Override
    public Result analyze(Long shopId) {
        Shop shop = shopService.getById(shopId);
        if (shop == null) {
            throw new BizException(ErrorCode.SHOP_NOT_FOUND);
        }

        long todayBookings = bookingService.countToday(shopId);
        long pendingBookings = bookingService.countPending(shopId);
        long pendingReplies = replyService.countPending(shopId);
        long activeVouchers = voucherService.countActive(shopId);

        Map<String, Object> orderStats = new LinkedHashMap<>();
        orderStats.put("unpaid", orderMapper.countByShopAndStatus(shopId, 1));
        orderStats.put("paid", orderMapper.countByShopAndStatus(shopId, 2));
        orderStats.put("used", orderMapper.countByShopAndStatus(shopId, 3));
        orderStats.put("cancelled", orderMapper.countByShopAndStatus(shopId, 4));
        orderStats.put("refunding", orderMapper.countByShopAndStatus(shopId, 5));
        orderStats.put("refunded", orderMapper.countByShopAndStatus(shopId, 6));

        long revenueCents = orderMapper.revenueByShop(shopId);
        orderStats.put("revenueCents", revenueCents);
        orderStats.put("revenueYuan", String.format("%.2f", revenueCents / 100.0));

        List<Map<String, Object>> comments = new ArrayList<>();
        for (BlogComments comment : replyService.recentComments(shopId, MAX_COMMENTS)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("content", comment.getContent());
            item.put("liked", comment.getLiked() == null ? 0 : comment.getLiked());
            comments.add(item);
        }

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("shopName", shop.getName());
        params.put("todayBookings", todayBookings);
        params.put("pendingBookings", pendingBookings);
        params.put("pendingReplies", pendingReplies);
        params.put("activeVouchers", activeVouchers);
        params.put("orderStats", toJson(orderStats));
        params.put("comments", toJson(comments));

        try {
            Map<String, Object> result = agentClient.runSkill("shop_analysis", params);
            // 原始统计一起返回，前端可以左侧放数字、右侧放 AI 结论
            result.put("stats", orderStats);
            return Result.ok(result);
        } catch (AiServiceException e) {
            log.warn("AI 经营分析失败，返回模板降级: shopId={}", shopId, e);
            Map<String, Object> fallback = new LinkedHashMap<>();
            fallback.put("degraded", true);
            fallback.put("text", "AI 分析暂时不可用。当前有 " + pendingReplies
                    + " 条待回复评价、" + pendingBookings + " 个待确认预约，"
                    + "在售券 " + activeVouchers + " 张。");
            fallback.put("stats", orderStats);
            return Result.ok(fallback);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("经营分析数据序列化失败", e);
        }
    }
}