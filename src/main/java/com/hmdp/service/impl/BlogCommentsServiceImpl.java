package com.hmdp.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.common.Result;
import com.hmdp.common.context.UserHolder;
import com.hmdp.common.exception.BizException;
import com.hmdp.common.exception.ErrorCode;
import com.hmdp.domain.dto.CommentCreateDTO;
import com.hmdp.domain.dto.UserDTO;
import com.hmdp.domain.po.Blog;
import com.hmdp.domain.po.BlogComments;
import com.hmdp.domain.po.ShopReply;
import com.hmdp.domain.po.User;
import com.hmdp.mapper.BlogCommentsMapper;
import com.hmdp.mapper.ShopReplyMapper;
import com.hmdp.service.IBlogCommentsService;
import com.hmdp.service.IBlogService;
import com.hmdp.service.IUserService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class BlogCommentsServiceImpl extends ServiceImpl<BlogCommentsMapper, BlogComments>
        implements IBlogCommentsService {

    @Resource
    private IUserService userService;

    @Resource
    private IBlogService blogService;

    @Resource
    private ShopReplyMapper shopReplyMapper;

    @Override
    public Result queryByBlog(Long blogId) {
        List<BlogComments> comments = query()
                .eq("blog_id", blogId)
                .eq("status", 0)
                .orderByDesc("create_time")
                .list();
        if (comments.isEmpty()) {
            return Result.ok(comments);
        }
        fillUsers(comments);
        fillReplies(comments);
        return Result.ok(comments);
    }

    @Override
    @Transactional
    public Result saveComment(CommentCreateDTO dto) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        Blog blog = blogService.getById(dto.getBlogId());
        if (blog == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "笔记不存在");
        }

        BlogComments comment = new BlogComments()
                .setUserId(user.getId())
                .setBlogId(dto.getBlogId())
                .setParentId(dto.getParentId() == null ? 0L : dto.getParentId())
                .setAnswerId(dto.getAnswerId() == null ? 0L : dto.getAnswerId())
                .setContent(dto.getContent())
                .setLiked(0)
                .setStatus(false);
        save(comment);

        // 笔记的评论数 +1
        blogService.update()
                .setSql("comments = comments + 1")
                .eq("id", dto.getBlogId())
                .update();

        return Result.ok(comment.getId());
    }

    private void fillUsers(List<BlogComments> comments) {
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

    private void fillReplies(List<BlogComments> comments) {
        List<Long> commentIds = comments.stream().map(BlogComments::getId).toList();
        List<ShopReply> replies = shopReplyMapper.selectList(Wrappers.<ShopReply>lambdaQuery()
                .in(ShopReply::getCommentId, commentIds));
        Map<Long, ShopReply> replyMap = replies.stream()
                .collect(Collectors.toMap(ShopReply::getCommentId, Function.identity(), (a, b) -> a));
        for (BlogComments comment : comments) {
            comment.setReply(replyMap.get(comment.getId()));
        }
    }
}