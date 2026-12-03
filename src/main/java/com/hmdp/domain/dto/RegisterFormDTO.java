package com.hmdp.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 注册入参：手机号 + 验证码 + 密码。
 *
 * 验证码和登录共用同一个 Redis key（login:code:<phone>），
 * 所以注册前也要先调 POST /user/code 发一次。
 */
@Data
public class RegisterFormDTO {

    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    @NotBlank(message = "验证码不能为空")
    @Pattern(regexp = "^\\d{6}$", message = "验证码必须是 6 位数字")
    private String code;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 32, message = "密码长度需要 6~32 位")
    private String password;
}