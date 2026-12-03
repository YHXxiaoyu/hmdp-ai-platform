package com.hmdp.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.common.Result;
import com.hmdp.common.context.UserHolder;
import com.hmdp.common.exception.BizException;
import com.hmdp.common.exception.ErrorCode;
import com.hmdp.domain.dto.BookingCreateDTO;
import com.hmdp.domain.dto.UserDTO;
import com.hmdp.domain.po.Notice;
import com.hmdp.domain.po.Shop;
import com.hmdp.domain.po.ShopBooking;
import com.hmdp.mapper.ShopBookingMapper;
import com.hmdp.service.INoticeService;
import com.hmdp.service.IShopBookingService;
import com.hmdp.service.IShopService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ShopBookingServiceImpl extends ServiceImpl<ShopBookingMapper, ShopBooking>
        implements IShopBookingService {

    private static final int PAGE_SIZE = 10;

    @Resource
    private IShopService shopService;

    @Resource
    private INoticeService noticeService;

    @Override
    @Transactional
    public Result create(BookingCreateDTO dto) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }

        Shop shop = shopService.getById(dto.getShopId());
        if (shop == null) {
            throw new BizException(ErrorCode.SHOP_NOT_FOUND);
        }
        if (Integer.valueOf(2).equals(shop.getStatus())) {
            throw new BizException(ErrorCode.SHOP_CLOSED);
        }

        // 同一用户、同一店、同一天同一时段，只能有一个有效预约
        // 改成（count 直接挂在链上）
        long exists = query()
                .eq("user_id", user.getId())
                .eq("shop_id", dto.getShopId())
                .eq("booking_date", dto.getBookingDate())
                .eq("time_slot", dto.getTimeSlot())
                .in("status", ShopBooking.STATUS_PENDING, ShopBooking.STATUS_CONFIRMED)
                .count();
        if (exists > 0) {
            throw new BizException(ErrorCode.CONFLICT, "这个时段你已经预约过了");
        }

        ShopBooking booking = new ShopBooking()
                .setShopId(dto.getShopId())
                .setUserId(user.getId())
                .setBookingDate(dto.getBookingDate())
                .setTimeSlot(dto.getTimeSlot())
                .setPeople(dto.getPeople())
                .setContactName(dto.getContactName())
                .setContactPhone(dto.getContactPhone())
                .setRemark(dto.getRemark())
                .setStatus(ShopBooking.STATUS_PENDING);
        save(booking);

        // 通知店主有新预约；店铺没有 owner_id 时 notify 内部会跳过
        String who = user.getNickName() == null ? "用户" : user.getNickName();
        noticeService.notify(
                shop.getOwnerId(),
                Notice.TYPE_BOOKING,
                "有新的预约",
                who + " 预约了 " + dto.getBookingDate() + " " + dto.getTimeSlot()
                        + "，" + dto.getPeople() + " 人，联系电话 " + dto.getContactPhone(),
                "booking", booking.getId(), dto.getShopId());

        return Result.ok(booking.getId());
    }

    @Override
    public Result myBookings(Integer current) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }

        Page<ShopBooking> page = query()
                .eq("user_id", user.getId())
                .orderByDesc("create_time")
                .page(new Page<>(current == null ? 1 : current, PAGE_SIZE));
        fillShopNames(page.getRecords());
        return Result.ok(page.getRecords(), page.getTotal());
    }

    @Override
    @Transactional
    public Result cancel(Long bookingId) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }

        ShopBooking booking = getById(bookingId);
        if (booking == null || !user.getId().equals(booking.getUserId())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "预约不存在");
        }

        // 条件更新：只有待确认/已确认的才能取消，防止重复取消
        boolean updated = update()
                .set("status", ShopBooking.STATUS_CANCELLED)
                .eq("id", bookingId)
                .in("status", ShopBooking.STATUS_PENDING, ShopBooking.STATUS_CONFIRMED)
                .update();
        if (!updated) {
            throw new BizException(ErrorCode.ORDER_STATUS_INVALID, "这个预约已经不能取消了");
        }

        // 告诉店主这单被取消了，免得白准备
        Shop shop = shopService.getById(booking.getShopId());
        if (shop != null) {
            noticeService.notify(
                    shop.getOwnerId(),
                    Notice.TYPE_BOOKING,
                    "用户取消了预约",
                    "用户取消了 " + booking.getBookingDate() + " "
                            + booking.getTimeSlot() + " 的预约。",
                    "booking", bookingId, booking.getShopId());
        }

        return Result.ok();
    }

    @Override
    public Result listByShop(Long shopId, LocalDate date, Integer status, Integer current) {
        Page<ShopBooking> page = query()
                .eq("shop_id", shopId)
                .eq(date != null, "booking_date", date)
                .eq(status != null, "status", status)
                .orderByAsc("booking_date")
                .orderByAsc("time_slot")
                .page(new Page<>(current == null ? 1 : current, 20));
        return Result.ok(page.getRecords(), page.getTotal());
    }

    @Override
    @Transactional
    public Result updateStatus(Long shopId, Long bookingId, Integer status) {
        if (status == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "status 不能为空");
        }

        ShopBooking booking = getById(bookingId);
        if (booking == null || !shopId.equals(booking.getShopId())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "预约不存在");
        }

        int from = booking.getStatus();
        boolean allowed;
        switch (status) {
            case ShopBooking.STATUS_CONFIRMED -> allowed = from == ShopBooking.STATUS_PENDING;
            case ShopBooking.STATUS_COMPLETED -> allowed = from == ShopBooking.STATUS_CONFIRMED;
            case ShopBooking.STATUS_REJECTED -> allowed = from == ShopBooking.STATUS_PENDING;
            default -> allowed = false;
        }
        if (!allowed) {
            throw new BizException(ErrorCode.ORDER_STATUS_INVALID, "当前状态不允许这个操作");
        }

        // 带原状态做条件更新：两个店员同时点"确认"时只有一个人成功
        boolean updated = update()
                .set("status", status)
                .eq("id", bookingId)
                .eq("status", from)
                .update();
        if (!updated) {
            throw new BizException(ErrorCode.CONFLICT, "预约状态已变化，请刷新后重试");
        }

        // 状态变了就通知预约人，三种结果各写各的话术
        String when = booking.getBookingDate() + " " + booking.getTimeSlot();
        String people = booking.getPeople() + " 人";
        if (status == ShopBooking.STATUS_CONFIRMED) {
            noticeService.notify(booking.getUserId(), Notice.TYPE_BOOKING, "预约已确认",
                    "你预约的 " + when + "（" + people + "）已确认，请按时到店。",
                    "booking", bookingId, shopId);
        } else if (status == ShopBooking.STATUS_REJECTED) {
            noticeService.notify(booking.getUserId(), Notice.TYPE_BOOKING, "预约未通过",
                    "很抱歉，商家无法接待你 " + when + "（" + people + "）的预约，请改约其他时段。",
                    "booking", bookingId, shopId);
        } else if (status == ShopBooking.STATUS_COMPLETED) {
            noticeService.notify(booking.getUserId(), Notice.TYPE_BOOKING, "预约已完成",
                    "你在 " + when + " 的预约已完成，欢迎发布到店评价。",
                    "booking", bookingId, shopId);
        }

        return Result.ok();
    }

    @Override
    public long countToday(Long shopId) {
        return query()
                .eq("shop_id", shopId)
                .eq("booking_date", LocalDate.now())
                .in("status", ShopBooking.STATUS_PENDING, ShopBooking.STATUS_CONFIRMED)
                .count();
    }

    @Override
    public long countPending(Long shopId) {
        return query()
                .eq("shop_id", shopId)
                .eq("status", ShopBooking.STATUS_PENDING)
                .count();
    }

    /** 批量补店铺名，避免列表里每条都查一次库 */
    private void fillShopNames(List<ShopBooking> bookings) {
        if (bookings == null || bookings.isEmpty()) {
            return;
        }
        List<Long> shopIds = bookings.stream().map(ShopBooking::getShopId).distinct().toList();
        Map<Long, Shop> shopMap = shopService.listByIds(shopIds).stream()
                .collect(Collectors.toMap(Shop::getId, Function.identity()));
        for (ShopBooking booking : bookings) {
            Shop shop = shopMap.get(booking.getShopId());
            if (shop != null) {
                booking.setShopName(shop.getName());
            }
        }
    }
}