package com.hmdp.controller;

import com.hmdp.common.Result;
import com.hmdp.domain.dto.BookingCreateDTO;
import com.hmdp.service.IShopBookingService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户侧：预约。
 */
@RestController
@RequestMapping("/booking")
public class BookingController {

    @Resource
    private IShopBookingService bookingService;

    /** 提交预约 */
    @PostMapping
    public Result create(@Valid @RequestBody BookingCreateDTO dto) {
        return bookingService.create(dto);
    }

    /** 我的预约 */
    @GetMapping("/mine")
    public Result mine(@RequestParam(value = "current", defaultValue = "1") Integer current) {
        return bookingService.myBookings(current);
    }

    /** 取消预约 */
    @PutMapping("/{id}/cancel")
    public Result cancel(@PathVariable("id") Long id) {
        return bookingService.cancel(id);
    }
}