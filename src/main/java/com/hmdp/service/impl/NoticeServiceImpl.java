package com.hmdp.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.common.Result;
import com.hmdp.domain.po.Notice;
import com.hmdp.domain.vo.UnreadCountVO;
import com.hmdp.mapper.NoticeMapper;
import com.hmdp.service.INoticeService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Arrays;

@Service
public class NoticeServiceImpl extends ServiceImpl<NoticeMapper, Notice>
        implements INoticeService {

    private static final int PAGE_SIZE = 10;

    @Override
    public void notify(Long userId, String type, String title, String content,
                       String bizType, Long bizId, Long shopId) {
        // 没有收件人就跳过：老店铺 owner_id 为空时不应该让业务报错
        if (userId == null) {
            return;
        }

        Notice notice = new Notice()
                .setUserId(userId)
                .setType(type)
                .setTitle(title)
                .setContent(content)
                .setBizType(bizType)
                .setBizId(bizId)
                .setShopId(shopId)
                .setIsRead(false)
                .setCreateTime(LocalDateTime.now());
        save(notice);
    }

    @Override
    public Result list(Long userId, Integer current, String type) {
        // type 支持逗号分隔：前端「交易」这一栏同时查订单和预约
        String[] types = StringUtils.hasText(type)
                ? Arrays.stream(type.split(",")).map(String::trim).filter(StringUtils::hasText).toArray(String[]::new)
                : null;
        Page<Notice> page = query()
                .eq("user_id", userId)
                .in(types != null && types.length > 0, "type", (Object[]) types)
                .orderByDesc("create_time")
                .orderByDesc("id")
                .page(new Page<>(current == null ? 1 : current, PAGE_SIZE));
        return Result.ok(page.getRecords(), page.getTotal());
    }

    @Override
    public UnreadCountVO unreadCount(Long userId) {
        // 四次 count 走的是同一个复合索引 (user_id, is_read)，压力很小；
        // 类型维度是给前端分 tab 用的，不做也能跑，但演示时更好看
        long total = query().eq("user_id", userId).eq("is_read", false).count();
        long reply = query().eq("user_id", userId).eq("is_read", false)
                .eq("type", Notice.TYPE_REPLY).count();
        long booking = query().eq("user_id", userId).eq("is_read", false)
                .eq("type", Notice.TYPE_BOOKING).count();
        long order = query().eq("user_id", userId).eq("is_read", false)
                .eq("type", Notice.TYPE_ORDER).count();
        return new UnreadCountVO(total, reply, booking, order);
    }

    @Override
    public void markRead(Long userId, Long noticeId) {
        // 归属 + 未读条件都写进 WHERE：
        // 别人的通知、已经读过的通知都只会更新 0 行，静默忽略
        update()
                .set("is_read", true)
                .set("read_time", LocalDateTime.now())
                .eq("id", noticeId)
                .eq("user_id", userId)
                .eq("is_read", false)
                .update();
    }

    @Override
    public void markAllRead(Long userId) {
        update()
                .set("is_read", true)
                .set("read_time", LocalDateTime.now())
                .eq("user_id", userId)
                .eq("is_read", false)
                .update();
    }
}