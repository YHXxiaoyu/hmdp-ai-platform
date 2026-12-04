package com.hmdp.unit;

import com.hmdp.common.Result;
import com.hmdp.domain.vo.DailyStatVO;
import com.hmdp.domain.vo.TopVoucherVO;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.IShopBookingService;
import com.hmdp.service.impl.ShopStatsServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/**
 * 商家数据看板的聚合逻辑：补零、汇总、客单价、天数上限。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ShopStatsServiceImplTest {

    private static final Long SHOP_ID = 1L;

    @Mock
    private VoucherOrderMapper voucherOrderMapper;

    @Mock
    private IShopBookingService bookingService;

    @InjectMocks
    private ShopStatsServiceImpl statsService;

    @SuppressWarnings("unchecked")
    private Map<String, Object> data(Result result) {
        return (Map<String, Object>) result.getData();
    }

    @Test
    @DisplayName("没有订单的日期补 0，趋势长度等于天数")
    void fillsMissingDaysWithZero() {
        LocalDate today = LocalDate.now();
        // 只返回最后一天的数据，前面 6 天应当补零
        when(voucherOrderMapper.dailyStats(anyLong(), any()))
                .thenReturn(List.of(new DailyStatVO(today.toString(), 3L, 30000L)));
        when(voucherOrderMapper.countRedeemedSince(anyLong(), any())).thenReturn(1L);
        when(voucherOrderMapper.countRefundedSince(anyLong(), any())).thenReturn(0L);
        when(voucherOrderMapper.countPendingPaySince(anyLong(), any())).thenReturn(2L);
        when(voucherOrderMapper.topVouchers(anyLong(), any())).thenReturn(List.of());
        when(bookingService.count(any())).thenReturn(4L);

        Map<String, Object> data = data(statsService.dashboard(SHOP_ID, 7));

        assertThat(data.get("days")).isEqualTo(7);
        List<DailyStatVO> trend = (List<DailyStatVO>) data.get("trend");
        assertThat(trend).hasSize(7);
        assertThat(trend.get(0).getDay()).isEqualTo(today.minusDays(6).toString());
        assertThat(trend.get(0).getOrders()).isZero();
        assertThat(trend.get(0).getRevenue()).isZero();
        assertThat(trend.get(6).getOrders()).isEqualTo(3L);
        assertThat(trend.get(6).getRevenue()).isEqualTo(30000L);
    }

    @Test
    @DisplayName("汇总营业额、订单数与客单价")
    void aggregatesOverview() {
        LocalDate today = LocalDate.now();
        when(voucherOrderMapper.dailyStats(anyLong(), any())).thenReturn(List.of(
                new DailyStatVO(today.minusDays(1).toString(), 2L, 10000L),
                new DailyStatVO(today.toString(), 3L, 20000L)));
        when(voucherOrderMapper.countRedeemedSince(anyLong(), any())).thenReturn(4L);
        when(voucherOrderMapper.countRefundedSince(anyLong(), any())).thenReturn(1L);
        when(voucherOrderMapper.countPendingPaySince(anyLong(), any())).thenReturn(2L);
        when(voucherOrderMapper.topVouchers(anyLong(), any())).thenReturn(List.of());
        when(bookingService.count(any())).thenReturn(6L);

        Map<String, Object> overview = (Map<String, Object>) data(
                statsService.dashboard(SHOP_ID, 7)).get("overview");

        assertThat(overview.get("revenue")).isEqualTo(30000L);
        assertThat(overview.get("orders")).isEqualTo(5L);
        assertThat(overview.get("avgPrice")).isEqualTo(6000L); // 30000 / 5
        assertThat(overview.get("redeemed")).isEqualTo(4L);
        assertThat(overview.get("refunded")).isEqualTo(1L);
        assertThat(overview.get("pendingPay")).isEqualTo(2L);
        assertThat(overview.get("bookings")).isEqualTo(6L);
    }

    @Test
    @DisplayName("零订单时客单价为 0，不出现除零")
    void avgPriceIsZeroWithoutOrders() {
        when(voucherOrderMapper.dailyStats(anyLong(), any())).thenReturn(List.of());
        when(voucherOrderMapper.countRedeemedSince(anyLong(), any())).thenReturn(0L);
        when(voucherOrderMapper.countRefundedSince(anyLong(), any())).thenReturn(0L);
        when(voucherOrderMapper.countPendingPaySince(anyLong(), any())).thenReturn(0L);
        when(voucherOrderMapper.topVouchers(anyLong(), any())).thenReturn(List.of());
        when(bookingService.count(any())).thenReturn(0L);

        Map<String, Object> overview = (Map<String, Object>) data(
                statsService.dashboard(SHOP_ID, 7)).get("overview");
        assertThat(overview.get("avgPrice")).isEqualTo(0L);
    }

    @Test
    @DisplayName("天数不传默认 7 天，传太大截到 90 天")
    void clampsDays() {
        when(voucherOrderMapper.dailyStats(anyLong(), any())).thenReturn(List.of());
        when(voucherOrderMapper.countRedeemedSince(anyLong(), any())).thenReturn(0L);
        when(voucherOrderMapper.countRefundedSince(anyLong(), any())).thenReturn(0L);
        when(voucherOrderMapper.countPendingPaySince(anyLong(), any())).thenReturn(0L);
        when(voucherOrderMapper.topVouchers(anyLong(), any())).thenReturn(List.of());
        when(bookingService.count(any())).thenReturn(0L);

        assertThat(data(statsService.dashboard(SHOP_ID, null)).get("days")).isEqualTo(7);
        assertThat(data(statsService.dashboard(SHOP_ID, 0)).get("days")).isEqualTo(7);
        assertThat(data(statsService.dashboard(SHOP_ID, 200)).get("days")).isEqualTo(90);

        int trendSize = ((List<?>) data(statsService.dashboard(SHOP_ID, 200)).get("trend")).size();
        assertThat(trendSize).isEqualTo(90);
    }
}
