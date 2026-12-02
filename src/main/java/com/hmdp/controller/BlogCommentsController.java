package com.hmdp.controller;

import com.hmdp.common.Result;
import com.hmdp.domain.dto.CommentCreateDTO;
import com.hmdp.service.IBlogCommentsService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 评价：用户看评价、发评价。
 */
@RestController
@RequestMapping("/blog-comments")
public class BlogCommentsController {

    @Resource
    private IBlogCommentsService commentsService;

    /** 某篇笔记下的评价列表（公开，不需要登录） */
    @GetMapping("/list/{blogId}")
    public Result list(@PathVariable("blogId") Long blogId) {
        return commentsService.queryByBlog(blogId);
    }

    /** 发表评价（需要登录） */
    @PostMapping
    public Result create(@Valid @RequestBody CommentCreateDTO dto) {
        return commentsService.saveComment(dto);
    }
}