package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.domain.dto.LoginFormDTO;
import com.hmdp.common.Result;
import com.hmdp.domain.po.User;

import jakarta.servlet.http.HttpSession;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IUserService extends IService<User> {

    /**
     * 发送手机验证码
     */
    Result sendCode(String phone, HttpSession session);

    /**
     * 登录功能
     * @param loginForm 登录参数，包含手机号、验证码；或者手机号、密码
     */
    Result login(LoginFormDTO loginForm, HttpSession session);

    /**
     * 登出：删除 Redis 中的登录令牌
     */
    Result logout(String token);

    /**
     * 签到功能
     * @return 无
     */
    Result sign();

    /**
     * 签到天数
     * @return
     */
    Result signCount();
}
