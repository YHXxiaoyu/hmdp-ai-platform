package com.hmdp.controller;

import cn.hutool.core.bean.BeanUtil;
import com.hmdp.common.Result;
import com.hmdp.common.context.UserHolder;
import com.hmdp.domain.dto.LoginFormDTO;
import com.hmdp.domain.dto.PasswordUpdateDTO;
import com.hmdp.domain.dto.ProfileUpdateDTO;
import com.hmdp.domain.dto.RegisterFormDTO;
import com.hmdp.domain.dto.UserDTO;
import com.hmdp.domain.po.User;
import com.hmdp.domain.po.UserInfo;
import com.hmdp.service.IUserInfoService;
import com.hmdp.service.IUserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Validated
@RestController
@RequestMapping("/user")
public class UserController {

    @Resource
    private IUserService userService;

    @Resource
    private IUserInfoService userInfoService;

    /**
     * 发送手机验证码
     */
    @PostMapping("code")
    public Result sendCode(
            @RequestParam("phone")
            @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确") String phone,
            HttpSession session) {
        return userService.sendCode(phone, session);
    }

    /**
     * 登录：手机号 + 验证码，或手机号 + 密码
     */
    @PostMapping("/login")
    public Result login(@Valid @RequestBody LoginFormDTO loginForm, HttpSession session) {
        return userService.login(loginForm, session);
    }

    /**
     * 注册：手机号 + 验证码 + 密码，成功后直接返回 token
     */
    @PostMapping("/register")
    public Result register(@Valid @RequestBody RegisterFormDTO dto) {
        return userService.register(dto);
    }

    /**
     * 设置 / 修改密码（需要登录）
     */
    @PutMapping("/password")
    public Result updatePassword(@Valid @RequestBody PasswordUpdateDTO dto) {
        return userService.updatePassword(dto);
    }

    /**
     * 登出功能：删除 Redis 中的 token
     *
     * @param token 请求头 Authorization 中的令牌
     */
    @PostMapping("/logout")
    public Result logout(@RequestHeader(value = "Authorization", required = false) String token) {
        return userService.logout(token);
    }

    @GetMapping("/me")
    public Result me() {
        UserDTO user = UserHolder.getUser();
        return Result.ok(user);
    }

    /**
     * 修改我的个人资料（昵称、头像、城市、简介、性别、生日）
     */
    @PutMapping("/me")
    public Result updateProfile(@RequestBody @Valid ProfileUpdateDTO dto) {
        return userService.updateProfile(dto);
    }

    @GetMapping("/info/{id}")
    public Result info(@PathVariable("id") Long userId) {
        UserInfo info = userInfoService.getById(userId);
        if (info == null) {
            return Result.ok();
        }
        info.setCreateTime(null);
        info.setUpdateTime(null);
        return Result.ok(info);
    }

    @GetMapping("/{id}")
    public Result queryUserById(@PathVariable("id") Long userId) {
        User user = userService.getById(userId);
        if (user == null) {
            return Result.ok();
        }
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);
        return Result.ok(userDTO);
    }

    /**
     * 签到功能
     */
    @PostMapping("/sign")
    public Result sign() {
        return userService.sign();
    }

    /**
     * 签到天数
     */
    @GetMapping("/sign/count")
    public Result signCount() {
        return userService.signCount();
    }
}