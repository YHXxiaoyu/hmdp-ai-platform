package com.hmdp.unit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmdp.client.AgentClient;
import com.hmdp.common.Result;
import com.hmdp.common.exception.BizException;
import com.hmdp.domain.po.Shop;
import com.hmdp.domain.po.ShopType;
import com.hmdp.domain.vo.SearchIntentVO;
import com.hmdp.service.IShopTypeService;
import com.hmdp.service.impl.ShopSearchServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * AI 搜索的编排逻辑：模型只解析意图，查库在 Java；模型挂了走关键词，关键词没结果再放宽。
 *
 * 这里用子类覆写 queryShops，验证的是「什么时候查、带不带关键词、类型怎么映射」，
 * 真正的 SQL 条件由 MyBatis-Plus 保证，不在这里测。
 */
class ShopSearchServiceImplTest {

    /** 记录每次查询入参，并按顺序返回预设结果 */
    private static class RecordingSearchService extends ShopSearchServiceImpl {

        final List<Long> typeIds = new ArrayList<>();
        final List<Boolean> withKeywordFlags = new ArrayList<>();
        final Deque<List<Shop>> answers = new ArrayDeque<>();

        @Override
        protected List<Shop> queryShops(Long typeId, SearchIntentVO intent, boolean withKeyword) {
            typeIds.add(typeId);
            withKeywordFlags.add(withKeyword);
            return answers.isEmpty() ? List.of() : answers.poll();
        }
    }

    private RecordingSearchService searchService;
    private IShopTypeService shopTypeService;
    private AgentClient agentClient;

    @BeforeEach
    void setUp() {
        shopTypeService = mock(IShopTypeService.class);
        agentClient = mock(AgentClient.class);

        searchService = new RecordingSearchService();
        ReflectionTestUtils.setField(searchService, "shopTypeService", shopTypeService);
        ReflectionTestUtils.setField(searchService, "agentClient", agentClient);
        ReflectionTestUtils.setField(searchService, "objectMapper", new ObjectMapper());

        when(shopTypeService.list()).thenReturn(List.of(
                new ShopType().setId(1L).setName("美食"),
                new ShopType().setId(2L).setName("酒店")));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> data(Result result) {
        return (Map<String, Object>) result.getData();
    }

    @Test
    @DisplayName("空关键词直接 400，不浪费一次模型调用")
    void rejectsBlankQuery() {
        assertThatThrownBy(() -> searchService.aiSearch("  "))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(400);
    }

    @Test
    @DisplayName("模型解析成功后按意图查库，类型名映射成 typeId")
    void appliesParsedIntent() {
        searchService.answers.add(List.of(
                new Shop().setId(1L).setName("蜀大侠火锅").setTypeId(1L)));
        when(agentClient.runSkill(eq("search_parse"), anyMap())).thenReturn(Map.of(
                "content", Map.of(
                        "keyword", "火锅",
                        "typeName", "美食",
                        "maxAvgPrice", 100,
                        "minScore", 4.5,
                        "explain", "找人均 100 以内的火锅")));

        Map<String, Object> data = data(searchService.aiSearch("人均100以内的火锅"));

        assertThat(data.get("degraded")).isEqualTo(false);
        assertThat(data.get("relaxed")).isEqualTo(false);
        assertThat(data.get("explain")).isEqualTo("找人均 100 以内的火锅");
        assertThat((List<?>) data.get("shops")).hasSize(1);

        // 「美食」映射到 typeId=1，第一次查询带关键词
        assertThat(searchService.typeIds).containsExactly(1L);
        assertThat(searchService.withKeywordFlags).containsExactly(true);

        @SuppressWarnings("unchecked")
        Map<String, Object> filters = (Map<String, Object>) data.get("filters");
        assertThat(filters).containsEntry("keyword", "火锅");
        assertThat(filters).containsEntry("typeName", "美食")
                .containsEntry("maxAvgPrice", 100)
                .containsEntry("minScore", 4.5);
    }

    @Test
    @DisplayName("模型不可用时降级成关键词搜索")
    void degradesToKeywordWhenModelFails() {
        when(agentClient.runSkill(eq("search_parse"), anyMap()))
                .thenThrow(new RuntimeException("python down"));

        Map<String, Object> data = data(searchService.aiSearch("火锅"));

        assertThat(data.get("degraded")).isEqualTo(true);
        assertThat(data.get("explain").toString()).contains("关键词");
        @SuppressWarnings("unchecked")
        Map<String, Object> filters = (Map<String, Object>) data.get("filters");
        assertThat(filters).containsEntry("keyword", "火锅");
    }

    @Test
    @DisplayName("关键词一条都没查到，自动放宽到同类店铺并标记 relaxed")
    void relaxesKeywordWhenNoResult() {
        // 第一次带关键词查不到，第二次放宽后查到
        searchService.answers.add(List.of());
        searchService.answers.add(List.of(
                new Shop().setId(3L).setName("江浙小馆").setTypeId(1L)));
        when(agentClient.runSkill(eq("search_parse"), anyMap())).thenReturn(Map.of(
                "content", Map.of(
                        "keyword", "茶餐厅",
                        "typeName", "美食",
                        "explain", "找茶餐厅")));

        Map<String, Object> data = data(searchService.aiSearch("茶餐厅"));

        assertThat(data.get("relaxed")).isEqualTo(true);
        assertThat(data.get("explain").toString()).contains("放宽");
        assertThat((List<?>) data.get("shops")).hasSize(1);
        // 两次查询都限定「美食」，第二次把关键词放宽掉
        assertThat(searchService.typeIds).containsExactly(1L, 1L);
        assertThat(searchService.withKeywordFlags).containsExactly(true, false);
    }

    @Test
    @DisplayName("模型返回空内容时也按降级处理")
    void degradesWhenModelReturnsNothing() {
        when(agentClient.runSkill(eq("search_parse"), anyMap())).thenReturn(Map.of());

        Map<String, Object> data = data(searchService.aiSearch("随便看看"));

        assertThat(data.get("degraded")).isEqualTo(true);
    }

    @Test
    @DisplayName("类型名不在库里时不加类型条件")
    void ignoresUnknownTypeName() {
        searchService.answers.add(List.of(new Shop().setId(4L).setName("烧烤摊")));
        when(agentClient.runSkill(eq("search_parse"), anyMap())).thenReturn(Map.of(
                "content", Map.of("keyword", "烧烤", "typeName", "不存在的类型")));

        data(searchService.aiSearch("烧烤"));

        assertThat(searchService.typeIds).containsExactly((Long) null);
    }
}
