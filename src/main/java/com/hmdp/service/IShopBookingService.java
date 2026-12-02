package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.common.Result;
import com.hmdp.domain.dto.BookingCreateDTO;
import com.hmdp.domain.po.ShopBooking;

import java.time.LocalDate;

public interface IShopBookingService extends IService<ShopBooking> {

    /** 用户提交预约 */
    Result create(BookingCreateDTO dto);

    /** 我的预约 */
    Result myBookings(Integer current);

    /** 用户取消预约 */
    Result cancel(Long bookingId);

    /** 商家查看本店预约，可按日期、状态筛选 */
    Result listByShop(Long shopId, LocalDate date, Integer status, Integer current);

    /** 商家改状态：1 确认 / 2 完成 / 4 拒绝 */
    Result updateStatus(Long shopId, Long bookingId, Integer status);

    /** 今日有效预约数（待确认 + 已确认） */
    long countToday(Long shopId);

    /** 待确认预约数 */
    long countPending(Long shopId);
}