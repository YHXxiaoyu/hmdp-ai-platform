package com.hmdp.domain.vo;

/**
 * 未读站内信统计。
 *
 * 单独包一层对象，而不是直接返回一个数字：
 * 以后想加「按类型未读」「最近一条预览」时，不用改接口结构。
 *
 * @param total   未读总数
 * @param reply   评价回复类未读
 * @param booking 预约类未读
 * @param order   订单类未读
 */
public record UnreadCountVO(long total, long reply, long booking, long order) {
}