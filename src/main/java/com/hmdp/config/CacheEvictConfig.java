package com.hmdp.config;

import com.hmdp.common.constant.RedisConstants;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/**
 * 注册 Redis 发布订阅监听容器。
 *
 * 容器启动后会订阅 cache:evict，收到消息交给 CacheEvictSubscriber。
 * 不做持久化：消息丢了最坏是某实例多等一次 L1 过期，不会影响正确性。
 */
@Configuration
public class CacheEvictConfig {

    @Bean
    public RedisMessageListenerContainer cacheEvictListenerContainer(
            RedisConnectionFactory connectionFactory,
            CacheEvictSubscriber subscriber) {

        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(subscriber,
                new ChannelTopic(RedisConstants.CACHE_EVICT_TOPIC));
        return container;
    }
}