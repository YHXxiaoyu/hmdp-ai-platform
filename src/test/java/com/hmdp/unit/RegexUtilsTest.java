package com.hmdp.unit;

import com.hmdp.utils.RegexUtils;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 登录入口的格式校验：手机号、验证码。
 */
class RegexUtilsTest {

    @Test
    @DisplayName("合法手机号通过")
    void acceptsValidPhones() {
        assertThat(RegexUtils.isPhoneInvalid("13800138000")).isFalse();
        assertThat(RegexUtils.isPhoneInvalid("19912345678")).isFalse();
        assertThat(RegexUtils.isPhoneInvalid("16600001111")).isFalse();
    }

    @Test
    @DisplayName("非法手机号被挡下")
    void rejectsInvalidPhones() {
        assertThat(RegexUtils.isPhoneInvalid(null)).isTrue();
        assertThat(RegexUtils.isPhoneInvalid("")).isTrue();
        assertThat(RegexUtils.isPhoneInvalid("1380013800")).isTrue();   // 少一位
        assertThat(RegexUtils.isPhoneInvalid("138001380001")).isTrue(); // 多一位
        assertThat(RegexUtils.isPhoneInvalid("23800138000")).isTrue();  // 不是 1 开头
        assertThat(RegexUtils.isPhoneInvalid("12800138000")).isTrue();  // 12 段不存在
        assertThat(RegexUtils.isPhoneInvalid("1380013800a")).isTrue();  // 含字母
    }

    @Test
    @DisplayName("验证码必须是 6 位字母或数字")
    void checksVerifyCode() {
        assertThat(RegexUtils.isCodeInvalid("123456")).isFalse();
        assertThat(RegexUtils.isCodeInvalid("abc123")).isFalse();
        assertThat(RegexUtils.isCodeInvalid("12345")).isTrue();
        assertThat(RegexUtils.isCodeInvalid("1234567")).isTrue();
        assertThat(RegexUtils.isCodeInvalid(null)).isTrue();
    }

    @Test
    @DisplayName("邮箱格式")
    void checksEmail() {
        assertThat(RegexUtils.isEmailInvalid("a@b.com")).isFalse();
        assertThat(RegexUtils.isEmailInvalid("a@b")).isTrue();
        assertThat(RegexUtils.isEmailInvalid("a b@c.com")).isTrue();
    }
}
