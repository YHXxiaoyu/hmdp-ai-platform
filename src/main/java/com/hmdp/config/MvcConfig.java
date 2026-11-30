package com.hmdp.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmdp.interceptor.InternalTokenInterceptor;
import com.hmdp.interceptor.LoginInterceptor;
import com.hmdp.interceptor.RefreshTokenInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.annotation.Resource;

@Configuration
public class MvcConfig implements WebMvcConfigurer {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private ObjectMapper objectMapper;

    /** 内部接口共享密钥，来自 .env 的 INTERNAL_TOKEN */
    @Value("${internal.token}")
    private String internalToken;

    public void addInterceptors(InterceptorRegistry registry) {
        // 内部接口鉴权：只作用于 /internal/**，最先执行，失败直接 401
        registry.addInterceptor(new InternalTokenInterceptor(internalToken, objectMapper))
                .addPathPatterns("/internal/**")
                .order(-1);

        // 登录拦截器（业务接口）
        registry.addInterceptor(new LoginInterceptor())
                .excludePathPatterns("/user/login", "/user/code", "/user/register", "/shop/**", "/blog/hot",
                        "/voucher/**", "/shop-type/**", "/upload/**", "/internal/**")
                .order(1);

        // 刷新令牌拦截器：内部接口不处理用户 token
        registry.addInterceptor(new RefreshTokenInterceptor(stringRedisTemplate))
                .addPathPatterns("/**")
                .excludePathPatterns("/internal/**")
                .order(0);
    }

}