package com.hmdp.domain.vo;

import lombok.Data;

/**
 * 热销券榜单一项：哪张券卖得好、卖了多少钱。
 */
@Data
public class TopVoucherVO {

    private Long voucherId;

    private String title;

    /** 销量（已支付 + 已核销） */
    private Long orders;

    /** 营业额（分） */
    private Long revenue;
}
