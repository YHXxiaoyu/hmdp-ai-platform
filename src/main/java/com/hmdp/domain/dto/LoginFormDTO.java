package com.hmdp.domain.dto;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 登录参数。
 * 支持两种登录方式：手机号 + 验证码，或手机号 + 密码。
 */
@Data
public class LoginFormDTO {

    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    /** 验证码登录时使用 */
    @Size(max = 6, message = "验证码长度不正确")
    private String code;

    /** 密码登录时使用 */
    @Size(max = 32, message = "密码太长")
    private String password;

    /** 验证码和密码至少填一个，否则没有可用凭证 */
    @AssertTrue(message = "验证码和密码至少填一个")
    public boolean isCredentialPresent() {
        return StrUtil.isNotBlank(code) || StrUtil.isNotBlank(password);
    }
}