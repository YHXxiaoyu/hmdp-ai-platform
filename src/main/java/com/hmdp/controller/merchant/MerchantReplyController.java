package com.hmdp.controller.merchant;

import com.hmdp.common.Result;
import com.hmdp.domain.dto.ReplyCreateDTO;
import com.hmdp.domain.dto.ReplyDraftDTO;
import com.hmdp.domain.dto.ReplyUpdateDTO;
import com.hmdp.service.IShopReplyService;
import com.hmdp.utils.MerchantGuard;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/**
 * 商家侧：评价回复。
 */
@RestController
@RequestMapping("/merchant/reply")
public class MerchantReplyController {

    @Resource
    private MerchantGuard merchantGuard;

    @Resource
    private IShopReplyService replyService;

    /** 本店待回复的评价 */
    @GetMapping("/{shopId}/pending")
    public Result pending(@PathVariable("shopId") Long shopId,
                          @RequestParam(value = "current", defaultValue = "1") Integer current) {
        merchantGuard.requireOwnShop(shopId);
        return replyService.pendingComments(shopId, current);
    }

    /** 本店已回复记录 */
    @GetMapping("/{shopId}")
    public Result list(@PathVariable("shopId") Long shopId,
                       @RequestParam(value = "current", defaultValue = "1") Integer current) {
        merchantGuard.requireOwnShop(shopId);
        return replyService.myReplies(shopId, current);
    }

    /** 回复一条评价 */
    @PostMapping("/{shopId}")
    public Result reply(@PathVariable("shopId") Long shopId,
                        @Valid @RequestBody ReplyCreateDTO dto) {
        merchantGuard.requireOwnShop(shopId);
        return replyService.reply(shopId, dto);
    }

    /** AI 生成一条回复草稿，商家编辑后再发布 */
    @PostMapping("/{shopId}/ai-draft")
    public Result aiDraft(@PathVariable("shopId") Long shopId,
                          @Valid @RequestBody ReplyDraftDTO dto) {
        merchantGuard.requireOwnShop(shopId);
        return replyService.aiDraft(shopId, dto.getCommentId());
    }

    /** 修改回复内容 */
    @PutMapping("/{shopId}/{replyId}")
    public Result update(@PathVariable("shopId") Long shopId,
                         @PathVariable("replyId") Long replyId,
                         @Valid @RequestBody ReplyUpdateDTO dto) {
        merchantGuard.requireOwnShop(shopId);
        return replyService.updateReply(shopId, replyId, dto);
    }

    /** 删除回复：删掉之后可以重新回复 */
    @DeleteMapping("/{shopId}/{replyId}")
    public Result delete(@PathVariable("shopId") Long shopId,
                         @PathVariable("replyId") Long replyId) {
        merchantGuard.requireOwnShop(shopId);
        return replyService.deleteReply(shopId, replyId);
    }
}