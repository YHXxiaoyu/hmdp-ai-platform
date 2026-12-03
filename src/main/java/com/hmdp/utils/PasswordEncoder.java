package com.hmdp.utils;

import cn.hutool.crypto.digest.BCrypt;

/**
 * 密码哈希工具。
 *
 * 用 BCrypt 而不是原来的「盐 + MD5」：
 * - BCrypt 自带随机盐，同一个密码每次算出来都不一样
 * - 计算慢（默认 10 轮），数据库泄露后暴力破解成本很高
 * - MD5 太快，几秒钟能跑几亿次，早就不适合存密码
 *
 * 数据库里只存 BCrypt 结果（$2a$10$...），永远不存明文。
 */
public class PasswordEncoder {

    /** 把明文密码加密成可入库的哈希 */
    public static String encode(String rawPassword) {
        return BCrypt.hashpw(rawPassword);
    }

    /**
     * 校验明文密码和数据库里的哈希是否匹配。
     * 参数顺序保持和历史调用一致：encodedPassword 在前。
     */
    public static boolean matches(String encodedPassword, String rawPassword) {
        if (encodedPassword == null || rawPassword == null || encodedPassword.isBlank()) {
            return false;
        }
        try {
            return BCrypt.checkpw(rawPassword, encodedPassword);
        } catch (IllegalArgumentException e) {
            // 库里不是合法的 BCrypt（例如老数据的空串），当作不匹配
            return false;
        }
    }
}