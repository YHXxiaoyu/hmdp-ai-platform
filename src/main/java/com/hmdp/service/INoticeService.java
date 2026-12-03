package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.common.Result;
import com.hmdp.domain.po.Notice;
import com.hmdp.domain.vo.UnreadCountVO;

/**
 * 站内信业务。
 *
 * notify() 是给其它业务调用的「写入口」，
 * 调用方必须处在自己的事务里（或由本方法加入调用方事务），
 * 这样业务数据和通知一起提交、一起回滚。
 */
public interface INoticeService extends IService<Notice> {

    /**
     * 写一条站内信。
     *
     * @param userId  收件人；为 null 时直接跳过（例如老店铺没有 owner_id）
     * @param type    Notice.TYPE_*
     * @param title   标题
     * @param content 正文
     * @param bizType 关联业务类型，可为 null
     * @param bizId   关联业务 id，可为 null
     * @param shopId  关联店铺 id，可为 null
     */
    void notify(Long userId, String type, String title, String content,
                String bizType, Long bizId, Long shopId);

    /** 我的站内信，按时间倒序分页；type 为空查全部 */
    Result list(Long userId, Integer current, String type);

    /** 未读统计 */
    UnreadCountVO unreadCount(Long userId);

    /** 标记一条已读；别人的通知静默忽略，不报 403（不泄露 id 是否存在） */
    void markRead(Long userId, Long noticeId);

    /** 全部标记已读 */
    void markAllRead(Long userId);
}