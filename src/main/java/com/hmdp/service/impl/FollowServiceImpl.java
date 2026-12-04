package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hmdp.common.Result;
import com.hmdp.common.context.UserHolder;
import com.hmdp.domain.dto.UserDTO;
import com.hmdp.domain.po.Blog;
import com.hmdp.domain.po.Follow;
import com.hmdp.domain.po.Notice;
import com.hmdp.domain.po.User;
import com.hmdp.mapper.BlogMapper;
import com.hmdp.mapper.FollowMapper;
import com.hmdp.service.IFollowService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.service.INoticeService;
import com.hmdp.service.IUserService;
import org.springframework.beans.BeanUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.Resource;
import java.time.ZoneId;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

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
public class FollowServiceImpl extends ServiceImpl<FollowMapper, Follow> implements IFollowService {
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private IUserService userService;

    @Resource
    private INoticeService noticeService;

    @Resource
    private BlogMapper blogMapper;

    /**
     * 关注 / 取关。
     *
     * 幂等：重复关注、重复取关都直接返回成功，不会重复写库；
     * 关注成功时给对方发一条"新的关注"消息，和关注记录同一个事务。
     */
    @Override
    @Transactional
    public Result follow(Long followUserId, Boolean isFollow) {
        UserDTO current = UserHolder.getUser();
        Long userId = current.getId();
        if (userId.equals(followUserId)) {
            return Result.fail("不能关注自己");
        }

        String key = "follow:" + userId;
        boolean exists = query()
                .eq("user_id", userId)
                .eq("follow_user_id", followUserId)
                .count() > 0;

        if (Boolean.TRUE.equals(isFollow)) {
            if (!exists) {
                Follow follow = new Follow();
                follow.setUserId(userId);
                follow.setFollowUserId(followUserId);
                save(follow);
                stringRedisTemplate.opsForSet().add(key, followUserId.toString());

                // 关注后把对方最近的笔记补进我的关注流，
                // 不然要等对方发新笔记，「关注」频道一直是空的
                backfillFeed(userId, followUserId);

                String nickName = current.getNickName() == null ? "有人" : current.getNickName();
                noticeService.notify(followUserId, Notice.TYPE_SYSTEM,
                        "新的关注", nickName + " 关注了你", "follow", userId, null);
            }
        } else {
            if (exists) {
                remove(new QueryWrapper<Follow>()
                        .eq("user_id", userId)
                        .eq("follow_user_id", followUserId));
            }
            stringRedisTemplate.opsForSet().remove(key, followUserId.toString());
        }
        return Result.ok();
    }

    /**
     * 判断是否关注了该用户
     */
    @Override
    public Result isFollow(Long followUserId) {

        Long userId = UserHolder.getUser().getId();
        Long count = query().eq("user_id", userId).eq("follow_user_id", followUserId).count();
        return Result.ok(count > 0);
    }

    /**
     * 查询共同关注的用户
     */
    @Override
    public Result followCommons(Long id) {
        Long userId = UserHolder.getUser().getId();
        String key = "follow:" + userId;
        String key2 = "follow:" + id;
        Set<String> intersect = stringRedisTemplate.opsForSet().intersect(key, key2);
        if(intersect == null || intersect.isEmpty()){
            return Result.ok(Collections.emptyList());
        }

        List<Long> ids = intersect.stream().map(Long::valueOf).collect(Collectors.toList());
      List<UserDTO> users=   userService.listByIds(ids)
                .stream()
                .map(user-> BeanUtil.copyProperties(user, UserDTO.class))
                .collect(Collectors.toList());

        return Result.ok(users);
    }

    /** 把被关注者最近 20 篇笔记写进我的关注流 ZSet，分数用发布时间 */
    private void backfillFeed(Long userId, Long followUserId) {
        List<Blog> recent = blogMapper.selectList(new LambdaQueryWrapper<Blog>()
                .eq(Blog::getUserId, followUserId)
                .orderByDesc(Blog::getCreateTime)
                .last("LIMIT 20"));
        if (recent.isEmpty()) {
            return;
        }
        String feedKey = FEED_KEY + userId;
        for (Blog blog : recent) {
            long score = blog.getCreateTime() == null
                    ? System.currentTimeMillis()
                    : blog.getCreateTime()
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli();
            stringRedisTemplate.opsForZSet().add(feedKey, blog.getId().toString(), score);
        }
    }

    /**
     * 关注数 / 粉丝数：两次 count，tb_follow 上都有索引
     */
    @Override
    public Result counts(Long userId) {
        Map<String, Long> counts = new HashMap<>(2);
        counts.put("following", query().eq("user_id", userId).count());
        counts.put("followers", query().eq("follow_user_id", userId).count());
        return Result.ok(counts);
    }

    /**
     * 关注列表 / 粉丝列表，按关注时间倒序，每页 20 个。
     */
    @Override
    public Result listUsers(Long userId, String type, Integer current) {
        boolean followers = "followers".equals(type);

        LambdaQueryWrapper<Follow> wrapper = new LambdaQueryWrapper<Follow>()
                .orderByDesc(Follow::getCreateTime);
        if (followers) {
            wrapper.eq(Follow::getFollowUserId, userId);
        } else {
            wrapper.eq(Follow::getUserId, userId);
        }

        Page<Follow> page = page(new Page<>(current == null ? 1 : current, 20), wrapper);
        List<Long> ids = page.getRecords().stream()
                .map(item -> followers ? item.getUserId() : item.getFollowUserId())
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }

        Map<Long, UserDTO> userMap = userService.listByIds(ids).stream()
                .collect(Collectors.toMap(User::getId,
                        user -> BeanUtil.copyProperties(user, UserDTO.class)));
        List<UserDTO> users = ids.stream()
                .map(userMap::get)
                .filter(Objects::nonNull)
                .toList();
        return Result.ok(users);
    }
}
