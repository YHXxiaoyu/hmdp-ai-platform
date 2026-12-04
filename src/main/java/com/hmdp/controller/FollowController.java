package com.hmdp.controller;


import com.hmdp.common.Result;
import com.hmdp.service.IFollowService;
import org.springframework.web.bind.annotation.*;

import jakarta.annotation.Resource;

/**
 * <p>
 *  前端控制器
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@RestController
@RequestMapping("/follow")
public class FollowController {
    @Resource
    private IFollowService followService;
    /**
     * 根据用户id查询是否关注了该用户
     */
    @PutMapping("/{id}/{isFollow}")
    public Result follow(@PathVariable("id") Long followUserId, @PathVariable("isFollow") Boolean isFollow){
        return followService.follow(followUserId, isFollow);
    }

    /**
     * 判断是否关注了该用户
     */
    @GetMapping("/or/not/{id}")
    public Result isFollow(@PathVariable("id") Long followUserId){
        return followService.isFollow(followUserId);
    }

    /**
     * 查询共同关注的用户
     */
    @GetMapping("/common/{id}")
    public Result followCommons(@PathVariable("id") Long id){
        return followService.followCommons(id);
    }

    /**
     * 关注数 / 粉丝数
     */
    @GetMapping("/counts/{id}")
    public Result counts(@PathVariable("id") Long userId) {
        return followService.counts(userId);
    }

    /**
     * 关注列表（type=following，默认）或粉丝列表（type=followers）
     */
    @GetMapping("/list/{id}")
    public Result listUsers(@PathVariable("id") Long userId,
                            @RequestParam(value = "type", defaultValue = "following") String type,
                            @RequestParam(value = "current", defaultValue = "1") Integer current) {
        return followService.listUsers(userId, type, current);
    }


}
