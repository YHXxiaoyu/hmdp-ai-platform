package com.hmdp.service;

import com.hmdp.common.Result;

/**
 * AI 经营分析：把看板、订单、评价汇总后交给 Python。
 */
public interface IShopAnalysisService {

    /** 生成店铺经营诊断；模型不可用时返回模板降级 */
    Result analyze(Long shopId);
}