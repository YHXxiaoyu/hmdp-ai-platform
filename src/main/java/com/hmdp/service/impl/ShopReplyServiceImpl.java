package com.hmdp.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.common.Result;
import com.hmdp.common.context.UserHolder;
import com.hmdp.common.exception.BizException;
import com.hmdp.common.exception.ErrorCode;
import com.hmdp.domain.dto.ReplyCreateDTO;
import com.hmdp.domain.dto.ReplyUpdateDTO;
import com.hmdp.domain.dto.UserDTO;
import com.hmdp.domain.po.Blog;
import com.hmdp.domain.po.BlogComments;
import com.hmdp.domain.po.Notice;
import com.hmdp.domain.po.ShopReply;
import com.hmdp.domain.po.User;
import com.hmdp.mapper.BlogCommentsMapper;
import com.hmdp.mapper.BlogMapper;
import com.hmdp.mapper.ShopReplyMapper;
import com.hmdp.service.INoticeService;
import com.hmdp.service.IShopReplyService;
import com.hmdp.service.IUserService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ShopReplyServiceImpl extends ServiceImpl<ShopReplyMapper, ShopReply>
        implements IShopReplyService {

    private static final int PAGE_SIZE = 10;

    @Resource
    private BlogMapper blogMapper;

    @Resource
    private BlogCommentsMapper blogCommentsMapper;

    @Resource
    private IUserService userService;

    @Resource
    private INoticeService noticeService;

    @Override
    public Result pendingComments(Long shopId, Integer current) {
        List<Long> blogIds = blogIdsOfShop(shopId);
        if (blogIds.isEmpty()) {
            return Result.ok(Collections.emptyList(), 0L);
        }

        Page<BlogComments> page = new Page<>(current == null ? 1 : current, PAGE_SIZE);
        blogCommentsMapper.selectPage(page, Wrappers.<BlogComments>lambdaQuery()
                .in(BlogComments::getBlogId, blogIds)
                .eq(BlogComments::getStatus, false)
                .notInSql(BlogComments::getId,
                        "SELECT comment_id FROM tb_shop_reply WHERE shop_id = " + shopId)
                .orderByDesc(BlogComments::getCreateTime));

        fillUsers(page.getRecords());
        return Result.ok(page.getRecords(), page.getTotal());
    }

    @Override
    public Result myReplies(Long shopId, Integer current) {
        Page<ShopReply> page = query()
                .eq("shop_id", shopId)
                .orderByDesc("create_time")
                .page(new Page<>(current == null ? 1 : current, PAGE_SIZE));

        fillCommentContents(page.getRecords());
        return Result.ok(page.getRecords(), page.getTotal());
    }

    @Override
    @Transactional
    public Result reply(Long shopId, ReplyCreateDTO dto) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }

        BlogComments comment = blogCommentsMapper.selectById(dto.getCommentId());
        if (comment == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "评价不存在");
        }
        Blog blog = blogMapper.selectById(comment.getBlogId());
        if (blog == null || !shopId.equals(blog.getShopId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "这条评价不属于你的店");
        }

        // 一条评价只能回复一次（表上还有唯一索引兜底）
        Long exists = query().eq("comment_id", dto.getCommentId()).count();
        if (exists > 0) {
            throw new BizException(ErrorCode.CONFLICT, "这条评价已经回复过了");
        }

        ShopReply reply = new ShopReply()
                .setShopId(shopId)
                .setCommentId(dto.getCommentId())
                .setMerchantId(user.getId())
                .setContent(dto.getContent());
        save(reply);

        // 和回复在同一个事务里写通知：回复失败就不该有通知
        noticeService.notify(
                comment.getUserId(),
                Notice.TYPE_REPLY,
                "商家回复了你的评价",
                "你的评价「" + ellipsis(comment.getContent(), 30) + "」收到了商家回复："
                        + ellipsis(dto.getContent(), 100),
                "reply", reply.getId(), shopId);

        return Result.ok(reply.getId());
    }

    @Override
    public long countPending(Long shopId) {
        List<Long> blogIds = blogIdsOfShop(shopId);
        if (blogIds.isEmpty()) {
            return 0;
        }
        return blogCommentsMapper.selectCount(Wrappers.<BlogComments>lambdaQuery()
                .in(BlogComments::getBlogId, blogIds)
                .eq(BlogComments::getStatus, false)
                .notInSql(BlogComments::getId,
                        "SELECT comment_id FROM tb_shop_reply WHERE shop_id = " + shopId));
    }

    @Override
    public List<BlogComments> recentComments(Long shopId, int limit) {
        List<Long> blogIds = blogIdsOfShop(shopId);
        if (blogIds.isEmpty()) {
            return Collections.emptyList();
        }
        int size = Math.max(1, Math.min(limit, 50));
        return blogCommentsMapper.selectList(Wrappers.<BlogComments>lambdaQuery()
                .in(BlogComments::getBlogId, blogIds)
                .eq(BlogComments::getStatus, false)
                .orderByDesc(BlogComments::getCreateTime)
                .last("LIMIT " + size));
    }

    @Override
    public Result updateReply(Long shopId, Long replyId, ReplyUpdateDTO dto) {
        ShopReply reply = getById(replyId);
        if (reply == null || !shopId.equals(reply.getShopId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "回复不存在");
        }
        update().set("content", dto.getContent()).eq("id", replyId).update();
        return Result.ok();
    }

    @Override
    public Result deleteReply(Long shopId, Long replyId) {
        ShopReply reply = getById(replyId);
        if (reply == null || !shopId.equals(reply.getShopId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "回复不存在");
        }
        removeById(replyId);
        return Result.ok();
    }

    /** 本店所有探店笔记的 id */
    private List<Long> blogIdsOfShop(Long shopId) {
        return blogMapper.selectList(Wrappers.<Blog>lambdaQuery()
                        .select(Blog::getId)
                        .eq(Blog::getShopId, shopId))
                .stream()
                .map(Blog::getId)
                .toList();
    }

    private void fillUsers(List<BlogComments> comments) {
        if (comments == null || comments.isEmpty()) {
            return;
        }
        Set<Long> userIds = comments.stream().map(BlogComments::getUserId).collect(Collectors.toSet());
        Map<Long, User> userMap = userService.listByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        for (BlogComments comment : comments) {
            User user = userMap.get(comment.getUserId());
            if (user != null) {
                comment.setName(user.getNickName());
                comment.setIcon(user.getIcon());
            }
        }
    }

    private void fillCommentContents(List<ShopReply> replies) {
        if (replies == null || replies.isEmpty()) {
            return;
        }
        List<Long> commentIds = replies.stream().map(ShopReply::getCommentId).toList();
        Map<Long, String> contentMap = blogCommentsMapper.selectBatchIds(commentIds).stream()
                .collect(Collectors.toMap(BlogComments::getId, BlogComments::getContent, (a, b) -> a));
        for (ShopReply reply : replies) {
            reply.setCommentContent(contentMap.get(reply.getCommentId()));
        }
    }

    /** 站内信正文有长度上限，截断后再拼进去 */
    private String ellipsis(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max) + "…";
    }
}