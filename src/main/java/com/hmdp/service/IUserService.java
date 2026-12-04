package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.common.Result;
import com.hmdp.domain.dto.LoginFormDTO;
import com.hmdp.domain.dto.PasswordUpdateDTO;
import com.hmdp.domain.dto.ProfileUpdateDTO;
import com.hmdp.domain.dto.RegisterFormDTO;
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
     * 登录功能：手机号 + 验证码，或手机号 + 密码
     * @param loginForm 登录参数
     */
    Result login(LoginFormDTO loginForm, HttpSession session);

    /**
     * 注册：手机号 + 验证码 + 密码，成功后直接返回 token。
     * 老用户（登录即注册留下的空密码账号）可以用同一接口补设密码。
     */
    Result register(RegisterFormDTO dto);

    /**
     * 登出：删除 Redis 中的登录令牌
     */
    Result logout(String token);

    /**
     * 设置或修改密码：首次设置不需要原密码，修改时必须校验原密码
     */
    Result updatePassword(PasswordUpdateDTO dto);

    /**
     * 修改个人资料：昵称、头像、城市、简介、性别、生日
     */
    Result updateProfile(ProfileUpdateDTO dto);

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