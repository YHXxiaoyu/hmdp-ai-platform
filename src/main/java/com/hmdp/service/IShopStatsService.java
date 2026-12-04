package com.hmdp.service;

import com.hmdp.common.Result;

/**
 * 商家端数据分析：指标 + 趋势 + 热销榜。
 */
public interface IShopStatsService {

    /**
     * @param shopId 店铺 id
     * @param days   统计天数：1 今日 / 7 近七天 / 30 近三十天
     */
    Result dashboard(Long shopId, Integer days);
}
