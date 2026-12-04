package com.hmdp.domain.vo;

import lombok.Data;

/**
 * 按天统计：营业额趋势图的一根柱子 / 一个点。
 */
@Data
public class DailyStatVO {

    /** yyyy-MM-dd */
    private String day;

    /** 当天订单数 */
    private Long orders;

    /** 当天营业额（分） */
    private Long revenue;

    public DailyStatVO() {
    }

    public DailyStatVO(String day, Long orders, Long revenue) {
        this.day = day;
        this.orders = orders;
        this.revenue = revenue;
    }
}
