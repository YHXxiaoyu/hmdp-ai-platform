package com.hmdp.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmdp.utils.TwoLevelCache;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 缓存失效广播的订阅者。
 *
 * 其他实例执行 evict 时发一条消息，这里收到后只清本实例的 L1。
 * 注意：不能在这里调用 twoLevelCache.evict()，否则会再次广播，形成循环。
 */
@Component
@Slf4j
public class CacheEvictSubscriber implements MessageListener {

    @Resource
    private TwoLevelCache twoLevelCache;

    @Resource
    private ObjectMapper objectMapper;

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        try {
            EvictMessage msg = objectMapper.readValue(body, EvictMessage.class);
            twoLevelCache.evictLocal(msg.prefix(), msg.key());
            log.debug("收到缓存失效广播，已清 L1: {}{}", msg.prefix(), msg.key());
        } catch (Exception e) {
            log.warn("解析缓存失效广播失败: {}", body, e);
        }
    }

    /** 广播报文：prefix + key，够用且不容易解析错 */
    public record EvictMessage(String prefix, String key) {
    }
}