package com.hmdp.service.impl;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmdp.client.AgentClient;
import com.hmdp.common.Result;
import com.hmdp.common.exception.BizException;
import com.hmdp.common.exception.ErrorCode;
import com.hmdp.domain.po.Shop;
import com.hmdp.domain.po.ShopType;
import com.hmdp.domain.vo.SearchIntentVO;
import com.hmdp.service.IShopSearchService;
import com.hmdp.service.IShopService;
import com.hmdp.service.IShopTypeService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * AI 搜索。
 *
 * 分工：LLM 只做意图解析，查库、排序、分页都在 Java；
 * 模型不可用时降级成普通关键词搜索。
 */
@Service
@Slf4j
public class ShopSearchServiceImpl implements IShopSearchService {

    private static final int LIMIT = 20;

    @Resource
    private IShopService shopService;

    @Resource
    private IShopTypeService shopTypeService;

    @Resource
    private AgentClient agentClient;

    @Resource
    private ObjectMapper objectMapper;

    @Override
    public Result aiSearch(String query) {
        if (StrUtil.isBlank(query)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请输入搜索内容");
        }
        String q = query.trim();

        List<ShopType> types = shopTypeService.list();
        List<String> typeNames = types.stream()
                .map(ShopType::getName)
                .collect(Collectors.toList());

        SearchIntentVO intent;
        boolean degraded = false;
        try {
            Map<String, Object> params = new LinkedHashMap<>();
            params.put("query", q);
            params.put("typeNames", objectMapper.writeValueAsString(typeNames));

            Map<String, Object> result = agentClient.runSkill("search_parse", params);
            intent = objectMapper.convertValue(result.get("content"), SearchIntentVO.class);
            if (intent == null) {
                intent = fallbackIntent(q);
                degraded = true;
            }
        } catch (Exception e) {
            log.warn("AI 搜索意图解析失败，降级为关键词搜索: query={}", q, e);
            intent = fallbackIntent(q);
            degraded = true;
        }

        // 类型名 -> typeId
        Long typeId = null;
        if (StrUtil.isNotBlank(intent.getTypeName())) {
            String wanted = intent.getTypeName().trim();
            typeId = types.stream()
                    .filter(item -> wanted.equals(item.getName()))
                    .map(ShopType::getId)
                    .findFirst()
                    .orElse(null);
        }

        // 按解析结果查库；关键词查不到时放宽到同类店铺
        List<Shop> shops = queryShops(typeId, intent, true);
        boolean relaxed = false;
        if (shops.isEmpty() && StrUtil.isNotBlank(intent.getKeyword())) {
            shops = queryShops(typeId, intent, false);
            relaxed = !shops.isEmpty();
        }

        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("keyword", intent.getKeyword());
        filters.put("typeName", typeId == null ? "" : intent.getTypeName());
        filters.put("maxAvgPrice", intent.getMaxAvgPrice());
        filters.put("minScore", intent.getMinScore());

        String explain = StrUtil.isBlank(intent.getExplain())
                ? "按你的需求找到了这些店" : intent.getExplain();
        if (relaxed) {
            explain = explain + "（没找到含「" + intent.getKeyword() + "」的店，已放宽到同类店铺）";
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("query", q);
        data.put("degraded", degraded);
        data.put("relaxed", relaxed);
        data.put("explain", explain);
        data.put("filters", filters);
        data.put("shops", shops);
        return Result.ok(data);
    }

    /**
     * 按条件查店；withKeyword=false 表示放宽关键词。
     * protected 是为了单测能覆写这一层，不依赖真实 MyBatis-Plus 链式查询。
     */
    protected List<Shop> queryShops(Long typeId, SearchIntentVO intent, boolean withKeyword) {
        var chain = shopService.query().eq("status", 1);
        if (typeId != null) {
            chain.eq("type_id", typeId);
        }
        if (withKeyword && StrUtil.isNotBlank(intent.getKeyword())) {
            String keyword = intent.getKeyword().trim();
            chain.and(wrapper -> wrapper
                    .like("name", keyword)
                    .or().like("area", keyword)
                    .or().like("address", keyword));
        }
        if (intent.getMaxAvgPrice() != null) {
            chain.le("avg_price", intent.getMaxAvgPrice());
        }
        if (intent.getMinScore() != null) {
            chain.ge("score", (int) Math.round(intent.getMinScore() * 10));
        }
        return chain
                .orderByDesc("score")
                .orderByDesc("sold")
                .last("LIMIT " + LIMIT)
                .list();
    }

    private SearchIntentVO fallbackIntent(String query) {
        SearchIntentVO intent = new SearchIntentVO();
        intent.setKeyword(query);
        intent.setTypeName("");
        intent.setExplain("按关键词为你搜索相关店铺");
        return intent;
    }
}
