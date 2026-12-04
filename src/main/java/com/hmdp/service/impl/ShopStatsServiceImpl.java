package com.hmdp.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hmdp.common.Result;
import com.hmdp.domain.po.ShopBooking;
import com.hmdp.domain.vo.DailyStatVO;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.IShopBookingService;
import com.hmdp.service.IShopStatsService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ShopStatsServiceImpl implements IShopStatsService {

    private static final int MAX_DAYS = 90;

    @Resource
    private VoucherOrderMapper voucherOrderMapper;

    @Resource
    private IShopBookingService bookingService;

    @Override
    public Result dashboard(Long shopId, Integer days) {
        int range = days == null || days <= 0 ? 7 : Math.min(days, MAX_DAYS);
        LocalDate startDate = LocalDate.now().minusDays(range - 1L);
        LocalDateTime start = startDate.atStartOfDay();

        // 1. 按天聚合，没有订单的日期补 0，图表才不会断
        List<DailyStatVO> rows = voucherOrderMapper.dailyStats(shopId, start);
        Map<String, DailyStatVO> byDay = rows.stream()
                .collect(Collectors.toMap(DailyStatVO::getDay,
                        Function.identity(),
                        (first, second) -> first));

        List<DailyStatVO> trend = new ArrayList<>(range);
        for (int i = 0; i < range; i++) {
            String day = startDate.plusDays(i).toString();
            DailyStatVO item = byDay.get(day);
            trend.add(item != null ? item : new DailyStatVO(day, 0L, 0L));
        }

        // 2. 汇总指标
        long revenue = rows.stream()
                .mapToLong(item -> item.getRevenue() == null ? 0 : item.getRevenue())
                .sum();
        long orders = rows.stream()
                .mapToLong(item -> item.getOrders() == null ? 0 : item.getOrders())
                .sum();

        long bookings = bookingService.count(new LambdaQueryWrapper<ShopBooking>()
                .eq(ShopBooking::getShopId, shopId)
                .ge(ShopBooking::getCreateTime, start));

        Map<String, Object> overview = new LinkedHashMap<>();
        overview.put("revenue", revenue);
        overview.put("orders", orders);
        overview.put("avgPrice", orders == 0 ? 0 : revenue / orders);
        overview.put("redeemed", voucherOrderMapper.countRedeemedSince(shopId, start));
        overview.put("refunded", voucherOrderMapper.countRefundedSince(shopId, start));
        overview.put("pendingPay", voucherOrderMapper.countPendingPaySince(shopId, start));
        overview.put("bookings", bookings);

        // 3. 趋势 + 热销榜
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("days", range);
        result.put("overview", overview);
        result.put("trend", trend);
        result.put("topVouchers", voucherOrderMapper.topVouchers(shopId, start));
        return Result.ok(result);
    }
}
