package com.hmdp.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 设置 / 修改密码入参。
 *
 * 第一次设置密码时 oldPassword 可以不填；
 * 已经设置过的账号修改密码必须带原密码。
 */
@Data
public class PasswordUpdateDTO {

    /** 原密码；首次设置时可为空 */
    @Size(max = 32, message = "原密码太长")
    private String oldPassword;

    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 32, message = "新密码长度需要 6~32 位")
    private String newPassword;
}