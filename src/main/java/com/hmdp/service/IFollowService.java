package com.hmdp.service;

import com.hmdp.common.Result;
import com.hmdp.domain.po.Follow;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IFollowService extends IService<Follow> {

    /**
     * 根据用户id查询是否关注了该用户
     */
    Result follow(Long followUserId, Boolean isFollow);

    /**
     * 判断是否关注了该用户
     */
    Result isFollow(Long followUserId);

    /**
     * 查询共同关注的用户
     */
    Result followCommons(Long id);

    /**
     * 关注数 / 粉丝数
     */
    Result counts(Long userId);

    /**
     * 关注列表（type=following）或粉丝列表（type=followers）
     */
    Result listUsers(Long userId, String type, Integer current);
}
