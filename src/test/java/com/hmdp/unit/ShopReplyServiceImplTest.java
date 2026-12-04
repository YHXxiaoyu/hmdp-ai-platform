package com.hmdp.unit;

import com.hmdp.client.AgentClient;
import com.hmdp.common.Result;
import com.hmdp.common.exception.AiServiceException;
import com.hmdp.common.exception.BizException;
import com.hmdp.domain.po.Blog;
import com.hmdp.domain.po.BlogComments;
import com.hmdp.domain.po.Shop;
import com.hmdp.mapper.BlogCommentsMapper;
import com.hmdp.mapper.BlogMapper;
import com.hmdp.service.IShopService;
import com.hmdp.service.impl.ShopReplyServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 商家 AI 回复草稿：归属校验 + 模型不可用时的模板降级。
 *
 * 关键约定：AI 只生成草稿，不落库、不直接发出去。
 */
@ExtendWith(MockitoExtension.class)
class ShopReplyServiceImplTest {

    private static final Long SHOP_ID = 1L;
    private static final Long COMMENT_ID = 100L;

    @Mock
    private BlogCommentsMapper blogCommentsMapper;

    @Mock
    private BlogMapper blogMapper;

    @Mock
    private IShopService shopService;

    @Mock
    private AgentClient agentClient;

    @InjectMocks
    private ShopReplyServiceImpl replyService;

    @Test
    @DisplayName("评价不存在报 404")
    void rejectsMissingComment() {
        when(blogCommentsMapper.selectById(COMMENT_ID)).thenReturn(null);

        assertThatThrownBy(() -> replyService.aiDraft(SHOP_ID, COMMENT_ID))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(404);
    }

    @Test
    @DisplayName("评价不属于本店报 403")
    void rejectsCommentOfAnotherShop() {
        when(blogCommentsMapper.selectById(COMMENT_ID))
                .thenReturn(new BlogComments().setId(COMMENT_ID).setBlogId(9L).setContent("好吃"));
        when(blogMapper.selectById(9L)).thenReturn(new Blog().setId(9L).setShopId(2L));

        assertThatThrownBy(() -> replyService.aiDraft(SHOP_ID, COMMENT_ID))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(403);
        verify(agentClient, never()).runSkill(any(), anyMap());
    }

    @Test
    @DisplayName("正常调用模型并透传结果")
    void returnsModelDraft() {
        when(blogCommentsMapper.selectById(COMMENT_ID))
                .thenReturn(new BlogComments().setId(COMMENT_ID).setBlogId(9L).setContent("环境很好"));
        when(blogMapper.selectById(9L)).thenReturn(new Blog().setId(9L).setShopId(SHOP_ID));
        when(shopService.getById(SHOP_ID)).thenReturn(new Shop().setId(SHOP_ID).setName("拾味小馆"));

        Map<String, Object> draft = Map.of("content", Map.of("reply", "谢谢惠顾"));
        when(agentClient.runSkill(eq("reply_generate"), anyMap())).thenReturn(draft);

        Result result = replyService.aiDraft(SHOP_ID, COMMENT_ID);

        assertThat(result.getSuccess()).isTrue();
        assertThat(result.getData()).isEqualTo(draft);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> params = ArgumentCaptor.forClass(Map.class);
        verify(agentClient).runSkill(eq("reply_generate"), params.capture());
        assertThat(params.getValue())
                .containsEntry("shopName", "拾味小馆")
                .containsEntry("content", "环境很好");
    }

    @Test
    @DisplayName("模型不可用时返回模板回复，不让商家卡住")
    void fallsBackWhenAiUnavailable() {
        when(blogCommentsMapper.selectById(COMMENT_ID))
                .thenReturn(new BlogComments().setId(COMMENT_ID).setBlogId(9L).setContent("一般"));
        when(blogMapper.selectById(9L)).thenReturn(new Blog().setId(9L).setShopId(SHOP_ID));
        when(shopService.getById(SHOP_ID)).thenReturn(null);
        when(agentClient.runSkill(eq("reply_generate"), anyMap()))
                .thenThrow(new AiServiceException("connection refused"));

        Result result = replyService.aiDraft(SHOP_ID, COMMENT_ID);

        assertThat(result.getSuccess()).isTrue();
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat(data).containsEntry("degraded", true);
        @SuppressWarnings("unchecked")
        Map<String, Object> content = (Map<String, Object>) data.get("content");
        assertThat(content.get("reply").toString()).isNotBlank();
    }
}
