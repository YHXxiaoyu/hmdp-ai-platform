package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.common.Result;
import com.hmdp.domain.dto.CommentCreateDTO;
import com.hmdp.domain.po.BlogComments;

public interface IBlogCommentsService extends IService<BlogComments> {

    /** 某篇笔记下的评价（带评价人信息和商家回复） */
    Result queryByBlog(Long blogId);

    /** 用户发表评价 */
    Result saveComment(CommentCreateDTO dto);
}