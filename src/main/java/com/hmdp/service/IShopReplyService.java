package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.common.Result;
import com.hmdp.domain.dto.ReplyCreateDTO;
import com.hmdp.domain.dto.ReplyUpdateDTO;
import com.hmdp.domain.po.BlogComments;
import com.hmdp.domain.po.ShopReply;

import java.util.List;

public interface IShopReplyService extends IService<ShopReply> {

    /** 本店待回复的评价 */
    Result pendingComments(Long shopId, Integer current);

    /** 本店已回复记录 */
    Result myReplies(Long shopId, Integer current);

    /** 回复一条评价 */
    Result reply(Long shopId, ReplyCreateDTO dto);

    /** 待回复评价数（经营看板用） */
    long countPending(Long shopId);

    /** 最近评价（经营分析用），最多 limit 条 */
    List<BlogComments> recentComments(Long shopId, int limit);

    /** 让 AI 为一条评价生成回复草稿，商家可编辑后再发布 */
    Result aiDraft(Long shopId, Long commentId);

    /** 修改已发出的回复 */
    Result updateReply(Long shopId, Long replyId, ReplyUpdateDTO dto);

    /** 删除回复（删掉后可以重新回复） */
    Result deleteReply(Long shopId, Long replyId);
}