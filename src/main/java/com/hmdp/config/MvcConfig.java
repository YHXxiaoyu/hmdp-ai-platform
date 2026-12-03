package com.hmdp.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmdp.interceptor.InternalTokenInterceptor;
import com.hmdp.interceptor.LoginInterceptor;
import com.hmdp.interceptor.RefreshTokenInterceptor;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class MvcConfig implements WebMvcConfigurer {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private ObjectMapper objectMapper;

    /** 内部接口共享密钥，来自 .env 的 INTERNAL_TOKEN */
    @Value("${internal.token}")
    private String internalToken;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 内部接口鉴权：只作用于 /internal/**，最先执行，失败直接 401
        registry.addInterceptor(new InternalTokenInterceptor(internalToken, objectMapper))
                .addPathPatterns("/internal/**")
                .order(-1);

        // 登录拦截器（业务接口）
        registry.addInterceptor(new LoginInterceptor(objectMapper))
                .excludePathPatterns(
                        "/user/login", "/user/code", "/user/register",
                        "/shop/**", "/blog/hot", "/voucher/**", "/shop-type/**",
                        "/upload/**", "/internal/**",
                        // 支付渠道回调：没有用户 token，靠 X-Pay-Signature 验签
                        "/payment/callback",
                        // 修 BUG：Spring 的 /error 转发必须放行，否则 404 会被伪装成 401
                        "/error",
                        "/blog-comments/list/**",
                        // 接口文档：Knife4j / Swagger 的静态资源不需要登录
                        "/doc.html", "/webjars/**", "/v3/api-docs/**",
                        "/swagger-ui/**", "/swagger-resources/**", "/favicon.ico"
                )
                .order(1);

        // 刷新令牌拦截器：内部接口和文档也不处理用户 token
        registry.addInterceptor(new RefreshTokenInterceptor(stringRedisTemplate))
                .addPathPatterns("/**")
                .excludePathPatterns("/internal/**", "/doc.html", "/webjars/**",
                        "/v3/api-docs/**", "/swagger-ui/**", "/swagger-resources/**")
                .order(0);
    }
}