package com.hmdp.service;

import com.hmdp.common.Result;
import com.hmdp.domain.po.Blog;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IBlogService extends IService<Blog> {

    /**
     * 查询热门博客
     */
    Result queryHotBlog(Integer current);

    /**
     * 根据id查询博客
     */
    Result queryBlogById(Long id);

    /**
     * 更新博客点赞数
     */
    Result likeBlog(Long id);

    /**
     * 查询博客点赞数
     */
    Result queryBlogLikes(Long id);

    /**
     * 保存博客
     */
    Result saveBlog(Blog blog);

    /**
     * 查询博客
     */
    Result queryBlogOfFollow(Long max, Integer offset);
}
