package com.hmdp.unit;

import com.hmdp.utils.PasswordEncoder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 密码哈希：同一个密码每次结果不同（随机盐），但都能校验通过。
 */
class PasswordEncoderTest {

    @Test
    @DisplayName("同一密码两次加密结果不同")
    void saltMakesHashesDifferent() {
        String first = PasswordEncoder.encode("123456");
        String second = PasswordEncoder.encode("123456");
        assertThat(first).isNotEqualTo(second);
        assertThat(first).startsWith("$2");
    }

    @Test
    @DisplayName("正确密码校验通过，错误密码不通过")
    void matchesOnlyCorrectPassword() {
        String hash = PasswordEncoder.encode("s3cret!");
        assertThat(PasswordEncoder.matches(hash, "s3cret!")).isTrue();
        assertThat(PasswordEncoder.matches(hash, "s3cret")).isFalse();
        assertThat(PasswordEncoder.matches(hash, "")).isFalse();
    }

    @Test
    @DisplayName("空值与非 BCrypt 历史数据按不匹配处理")
    void handlesInvalidStoredValues() {
        assertThat(PasswordEncoder.matches(null, "123456")).isFalse();
        assertThat(PasswordEncoder.matches("", "123456")).isFalse();
        assertThat(PasswordEncoder.matches("   ", "123456")).isFalse();
        assertThat(PasswordEncoder.matches("not-a-bcrypt-hash", "123456")).isFalse();
        assertThat(PasswordEncoder.matches(PasswordEncoder.encode("123456"), null)).isFalse();
    }
}
