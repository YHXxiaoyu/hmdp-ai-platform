package com.hmdp.controller;

import com.hmdp.common.Result;
import com.hmdp.common.context.UserHolder;
import com.hmdp.common.exception.BizException;
import com.hmdp.common.exception.ErrorCode;
import com.hmdp.domain.dto.UserDTO;
import com.hmdp.service.INoticeService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 站内信。
 *
 * 全部接口都要登录（LoginInterceptor 默认拦截 /notice/**），
 * 只能操作自己的通知。
 */
@RestController
@RequestMapping("/notice")
public class NoticeController {

    @Resource
    private INoticeService noticeService;

    /** 我的站内信：type 可选 reply / booking / order */
    @GetMapping("/list")
    public Result list(@RequestParam(defaultValue = "1") Integer current,
                       @RequestParam(required = false) String type) {
        return noticeService.list(currentUserId(), current, type);
    }

    /** 头部铃铛的未读数 */
    @GetMapping("/unread-count")
    public Result unreadCount() {
        return Result.ok(noticeService.unreadCount(currentUserId()));
    }

    /** 标记单条已读 */
    @PutMapping("/{id}/read")
    public Result markRead(@PathVariable("id") Long id) {
        noticeService.markRead(currentUserId(), id);
        return Result.ok();
    }

    /** 全部已读 */
    @PutMapping("/read-all")
    public Result markAllRead() {
        noticeService.markAllRead(currentUserId());
        return Result.ok();
    }

    private Long currentUserId() {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return user.getId();
    }
}