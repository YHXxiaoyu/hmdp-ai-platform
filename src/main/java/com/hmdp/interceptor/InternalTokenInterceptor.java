package com.hmdp.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmdp.common.Result;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.lang.Nullable;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 内部接口鉴权拦截器。
 *
 * <p>只有携带正确 {@code X-Internal-Token} 请求头的服务才能访问 {@code /internal/**}。
 * 浏览器端永远拿不到这个 token，所以 Python 想读业务数据只能走这里，
 * 相当于给“Java 是唯一对外入口”这条边界加了一把锁。</p>
 *
 * <p>鉴权失败直接返回 HTTP 401 + 统一的 Result 结构，
 * 方便 Python 侧按同一个协议处理错误。</p>
 */
@Slf4j
public class InternalTokenInterceptor implements HandlerInterceptor {

    /** 请求头名称，Java / Python 两侧必须保持一致 */
    public static final String HEADER_NAME = "X-Internal-Token";

    private final String expectedToken;
    private final ObjectMapper objectMapper;

    public InternalTokenInterceptor(String expectedToken, ObjectMapper objectMapper) {
        this.expectedToken = expectedToken;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String provided = request.getHeader(HEADER_NAME);

        // 用常量时间比较，避免通过响应时间猜测 token 内容
        if (isMatch(provided)) {
            return true;
        }

        log.warn("内部接口鉴权失败, uri={}, remote={}", request.getRequestURI(), request.getRemoteAddr());
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail("内部接口鉴权失败")));
        return false;
    }

    private boolean isMatch(@Nullable String provided) {
        if (provided == null || expectedToken == null || expectedToken.isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(
                provided.getBytes(StandardCharsets.UTF_8),
                expectedToken.getBytes(StandardCharsets.UTF_8));
    }
}
