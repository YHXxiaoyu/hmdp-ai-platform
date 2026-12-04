package com.hmdp.domain.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/**
 * 修改个人资料。
 *
 * 昵称和头像存在 tb_user，城市 / 简介 / 性别 / 生日存在 tb_user_info；
 * 所有字段都可选，前端改哪个传哪个。
 */
@Data
public class ProfileUpdateDTO {

    /** 昵称，最长 20 个字 */
    @Size(max = 20, message = "昵称最多 20 个字")
    private String nickName;

    /** 头像地址，一般是上传接口返回的 URL */
    private String icon;

    /** 城市 */
    @Size(max = 20, message = "城市最多 20 个字")
    private String city;

    /** 个人简介 */
    @Size(max = 100, message = "简介最多 100 个字")
    private String introduce;

    /** true 男 / false 女，不传表示不改 */
    private Boolean gender;

    /** 生日 */
    private LocalDate birthday;
}
