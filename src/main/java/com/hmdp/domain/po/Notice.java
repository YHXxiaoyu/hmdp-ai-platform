package com.hmdp.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 站内信。
 *
 * 只服务用户端：商家回复评价、预约状态变化、订单状态变化时各写一条，
 * 前端头部铃铛显示未读数。
 *
 * 关键点：通知和业务事件在同一个事务里写。
 * 业务状态改了、通知没写出去，用户就永远收不到；反过来通知写了、
 * 业务回滚了，用户会看到一条不存在的消息。所以两者必须同生共死。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("tb_notice")
public class Notice implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 商家回复了评价 */
    public static final String TYPE_REPLY = "reply";
    /** 预约相关：新预约、确认、拒绝、取消 */
    public static final String TYPE_BOOKING = "booking";
    /** 订单相关：支付成功、超时取消 */
    public static final String TYPE_ORDER = "order";
    /** 系统公告，预留 */
    public static final String TYPE_SYSTEM = "system";

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 收件人 */
    private Long userId;

    /** 见上方 TYPE_* 常量 */
    private String type;

    private String title;

    private String content;

    /** 关联业务类型：reply / booking / order */
    private String bizType;

    /** 关联业务 id，前端可以据此跳到对应详情 */
    private Long bizId;

    /** 关联店铺，商家端跳转用 */
    private Long shopId;

    /** false 未读，true 已读 */
    private Boolean isRead;

    private LocalDateTime readTime;

    private LocalDateTime createTime;
}