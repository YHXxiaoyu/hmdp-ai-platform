package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.common.Result;
import com.hmdp.domain.dto.ScrollResult;
import com.hmdp.domain.dto.UserDTO;
import com.hmdp.domain.po.Blog;
import com.hmdp.domain.po.Follow;
import com.hmdp.domain.po.User;
import com.hmdp.mapper.BlogMapper;
import com.hmdp.service.IBlogService;
import com.hmdp.service.IFollowService;
import com.hmdp.service.IUserService;
import com.hmdp.common.constant.SystemConstants;
import com.hmdp.common.context.UserHolder;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.hmdp.common.constant.RedisConstants.BLOG_LIKED_KEY;
import static com.hmdp.common.constant.RedisConstants.FEED_KEY;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements IBlogService {
    /**
     * 查询热门博客
     */
    @Resource
    private IUserService userService;
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private IFollowService followService;


    @Override
    public Result queryHotBlog(Integer current) {
         //根据用户查询
        Page<Blog> page = query()
                .orderByDesc("liked")
                .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        // 获取当前页数据
        List<Blog> records = page.getRecords();
        // 批量补全用户信息和点赞状态，避免 N+1 查询
        fillBlogUsers(records);
        fillBlogLiked(records);
        return Result.ok(records);
    }

    /**
     * 根据id查询博客
     */
    @Override
    public Result queryBlogById(Long id) {
        Blog blog = getById(id);
        if(blog == null){
            return Result.fail("笔记不存在");
        }
        queryBlogUser(blog);
        isBlogLiked(blog);

        return Result.ok(blog);
    }

    private void isBlogLiked(Blog blog) {
        UserDTO user = UserHolder.getUser();
        if(user == null){
            // 用户未登录，无需查询是否 liked
            return;
        }
        Long userId = user.getId();
        String key = BLOG_LIKED_KEY + blog.getId();
        Double score = stringRedisTemplate.opsForZSet().score(key, userId.toString());
        blog.setIsLike(score != null);
    }
    /**
     * 更新博客点赞数
     */
    @Override
    public Result likeBlog(Long id) {
        Long userId = UserHolder.getUser().getId();
        String key = BLOG_LIKED_KEY+ id;
        Double score = stringRedisTemplate.opsForZSet().score(key, userId.toString());
        if(score == null){
            // 更新数据库
            boolean isSuccess = update().setSql("liked = liked + 1").eq("id", id).update();
           if(isSuccess){

               stringRedisTemplate.opsForZSet().add(key, userId.toString(), System.currentTimeMillis());
           }
        }else{
            // 取消点赞
            boolean isSuccess = update().setSql("liked = liked - 1").eq("id", id).update();
           if(isSuccess){
               stringRedisTemplate.opsForZSet().remove(key, userId.toString());
           }
        }
        return Result.ok();
    }
    /**
     * 查询博客点赞数
     */
    @Override
    public Result queryBlogLikes(Long id) {
        String key = BLOG_LIKED_KEY + id;
        Set<String> top5 = stringRedisTemplate.opsForZSet().range(key, 0, 4);
        if (top5 == null || top5.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        List<Long> ids = top5.stream().map(Long::valueOf).collect(Collectors.toList());
        String idStr = StrUtil.join(",", ids);
        List<UserDTO> userDTOS = userService.query()
                .in("id", ids).last("ORDER BY FIELD(id, " + idStr + ")").list()
                .stream()
                .map(user -> BeanUtil.copyProperties(user, UserDTO.class))
                .collect(Collectors.toList());

        return Result.ok(userDTOS);
    }

    /**
     * 保存博客
     */
    @Override
    public Result saveBlog(Blog blog) {
        // 获取登录用户
        UserDTO user = UserHolder.getUser();
       blog.setUserId(user.getId());
        // 保存探店博文
        boolean isSuccess = save(blog);
        if(!isSuccess){
            return Result.fail("保存失败");
        }
        List<Follow> follows = followService.query().eq("follow_user_id", user.getId()).list();
        if(follows != null && follows.size() > 0){
            for (Follow follow : follows) {
                Long userId = follow.getUserId();
                String key = FEED_KEY+userId;
                stringRedisTemplate.opsForZSet().add(key, blog.getId().toString(), System.currentTimeMillis());
            }
        }
        // 返回id
        return Result.ok(blog.getId());
    }

    /**
     * 查询关注的博主发布博客
     */
    @Override
    public Result queryBlogOfFollow(Long max, Integer offset) {
        Long userId = UserHolder.getUser().getId();
        String key = FEED_KEY + userId;
        Set<ZSetOperations.TypedTuple<String>> typedTuples = stringRedisTemplate
                .opsForZSet().reverseRangeByScoreWithScores(key, 0, max, offset, 2);

        if (typedTuples == null || typedTuples.isEmpty()) {
            // 统一返回 ScrollResult 结构，前端不用为「空」单独判类型
            ScrollResult empty = new ScrollResult();
            empty.setList(Collections.emptyList());
            empty.setMinTime(0L);
            empty.setOffset(0);
            return Result.ok(empty);
        }
        // 解析数据
        List<Long> ids = new ArrayList<>(typedTuples.size());
        long minTime =0;
        int os =1;
       for (ZSetOperations.TypedTuple<String> tuple : typedTuples){
           ids.add(Long.valueOf(tuple.getValue()));
          long time = tuple.getScore().longValue();
          if(time == minTime){
              os++;
          }else{
              minTime = time;
              os = 1;
          }
       }
        String idStr = StrUtil.join(",", ids);
        List<Blog> blogs = query().in("id", ids).last("ORDER BY FIELD(id, " + idStr + ")").list();
        fillBlogUsers(blogs);
        fillBlogLiked(blogs);
        ScrollResult r = new ScrollResult();
        r.setList(blogs);
        r.setMinTime(minTime);
        r.setOffset(os);
        return Result.ok(r);
    }

    private void queryBlogUser(Blog blog) {
        User user = userService.getById(blog.getUserId());
        if (user != null) {
            blog.setName(user.getNickName());
            blog.setIcon(user.getIcon());
        }
    }

    /**
     * 批量补全博客作者信息：一次 in 查询代替 N 次 getById。
     */
    private void fillBlogUsers(List<Blog> blogs) {
        if (CollUtil.isEmpty(blogs)) {
            return;
        }
        Set<Long> userIds = blogs.stream()
                .map(Blog::getUserId)
                .collect(Collectors.toSet());
        Map<Long, User> userMap = userService.listByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        for (Blog blog : blogs) {
            User user = userMap.get(blog.getUserId());
            if (user != null) {
                blog.setName(user.getNickName());
                blog.setIcon(user.getIcon());
            }
        }
    }

    /**
     * 批量查询当前用户是否点赞：用 pipeline 一次发多条 ZSCORE，减少网络往返。
     */
    private void fillBlogLiked(List<Blog> blogs) {
        UserDTO user = UserHolder.getUser();
        if (user == null || CollUtil.isEmpty(blogs)) {
            return;
        }
        String userId = user.getId().toString();
        List<Object> scores = stringRedisTemplate.executePipelined((RedisCallback<Object>) connection -> {
            for (Blog blog : blogs) {
                connection.zSetCommands().zScore(
                        (BLOG_LIKED_KEY + blog.getId()).getBytes(StandardCharsets.UTF_8),
                        userId.getBytes(StandardCharsets.UTF_8));
            }
            return null;
        });
        for (int i = 0; i < blogs.size(); i++) {
            Object score = i < scores.size() ? scores.get(i) : null;
            blogs.get(i).setIsLike(score instanceof Double);
        }
    }
}
