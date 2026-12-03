package com.hmdp.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 接口文档配置：一个 OpenAPI 元信息 + 四个分组。
 *
 * 分组的作用：/doc.html 左上角可以切换「用户端 / AI / 内部接口 / 商家端」，
 * 不会把四十多个接口混在一起找。
 *
 * 两个鉴权头只是声明，方便在 Knife4j 里点 Authorize 填值；
 * 真正的校验还是拦截器做的。
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI hmdpOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("黑马点评 AI 智能经营中台 API")
                        .description("Java 是唯一对外入口：用户端、AI 能力、内部服务接口")
                        .version("v1.0.0"))
                .components(new Components()
                        .addSecuritySchemes("UserToken", new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("Authorization")
                                .description("登录接口返回的 token"))
                        .addSecuritySchemes("InternalToken", new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-Internal-Token")
                                .description("服务间调用密钥，浏览器拿不到")));
    }

    /** 用户端：店铺、券、笔记、订单、站内信、支付 */
    @Bean
    public GroupedOpenApi userApi() {
        return GroupedOpenApi.builder()
                .group("01-user")
                .pathsToMatch("/user/**", "/shop/**", "/shop-type/**", "/voucher/**",
                        "/voucher-order/**", "/blog/**", "/blog-comments/**",
                        "/follow/**", "/upload/**", "/notice/**", "/payment/**")
                .build();
    }

    /** AI 能力：摘要、文案生成、智能客服 */
    @Bean
    public GroupedOpenApi aiApi() {
        return GroupedOpenApi.builder()
                .group("02-ai")
                .pathsToMatch("/ai/**")
                .build();
    }

    /** 内部接口：Python 调 Java，必须带 X-Internal-Token */
    @Bean
    public GroupedOpenApi internalApi() {
        return GroupedOpenApi.builder()
                .group("03-internal")
                .pathsToMatch("/internal/**")
                .build();
    }

    /** 商家端：店铺、券、预约、评价回复、订单核销 */
    @Bean
    public GroupedOpenApi merchantApi() {
        return GroupedOpenApi.builder()
                .group("04-merchant")
                .pathsToMatch("/merchant/**")
                .build();
    }
}