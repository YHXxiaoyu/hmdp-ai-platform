package com.hmdp.utils;

import cn.hutool.core.lang.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;

import jakarta.annotation.Resource;
import java.util.concurrent.TimeUnit;

public class SimpleRedisLock implements ILock {

    private String name;
    private static final String key_prefix = "lock:";
    private static final String ID_prefix = UUID.randomUUID().toString(true)+"-";

    private StringRedisTemplate stringRedisTemplate;

    public SimpleRedisLock(StringRedisTemplate stringRedisTemplate, String name) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.name = name;
    }


    @Override
    public boolean tryLock(long timeoutSec) {
        // 获取线程id
        String threadId = ID_prefix+Thread.currentThread().getId();
        // 尝试获取锁
        Boolean success = stringRedisTemplate.opsForValue()
                .setIfAbsent(key_prefix + name, threadId, timeoutSec, TimeUnit.SECONDS);
        return Boolean.TRUE.equals(success);
    }

    @Override
    public void unlock() {
        String threadId = ID_prefix+Thread.currentThread().getId();
        String Id = stringRedisTemplate.opsForValue().get(key_prefix + name);
        if (threadId.equals(Id)) {
        // 删除锁
        stringRedisTemplate.delete(key_prefix + name);
    }
}
}
