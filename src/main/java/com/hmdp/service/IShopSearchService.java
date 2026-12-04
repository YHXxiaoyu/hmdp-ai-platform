package com.hmdp.service;

import com.hmdp.common.Result;

/**
 * 用户端 AI 搜索：自然语言 -> 筛选条件 -> 店铺列表。
 */
public interface IShopSearchService {

    Result aiSearch(String query);
}
