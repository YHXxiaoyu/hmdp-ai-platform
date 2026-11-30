package com.hmdp.utils;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static com.hmdp.common.constant.RedisConstants.CACHE_NULL_TTL;

/**
 * 缓存工具类，封装三种常见缓存问题的处理方式：
 * 1. 缓存穿透：数据库查不到时缓存空值
 * 2. 缓存击穿：逻辑过期 + 异步重建
 * 3. 缓存雪崩：调用方给 TTL 加随机值
 */
@Component
@Slf4j
public class CacheClient {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 缓存重建线程池：
     * - 核心 2、最大 4，避免重建任务过多把数据库打垮
     * - 有界队列，队列满了交给调用线程兜底（CallerRunsPolicy），保证任务不丢
     * - daemon 线程，JVM 退出时不会卡住
     */
    private static final ExecutorService CACHE_REBUILD_EXECUTOR = new ThreadPoolExecutor(
            2, 4, 60L, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1000),
            r -> {
                Thread t = new Thread(r, "cache-rebuild");
                t.setDaemon(true);
                return t;
            },
            new ThreadPoolExecutor.CallerRunsPolicy()
    );

    /** 锁过期时间：30 秒，防止持锁线程崩溃后锁永远不释放 */
    private static final long LOCK_EXPIRE_SECONDS = 30L;

    /** 解锁脚本：只有 value 对得上才删除，避免误删别人的锁 */
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    /**
     * 普通写缓存，带 TTL。
     */
    public void set(String key, Object value, Long time, TimeUnit unit) {
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value), time, unit);
    }

    /**
     * 逻辑过期写缓存：不设置 Redis TTL，而是在 value 里记录一个“逻辑过期时间”。
     * 这样热点 key 不会真的消失，避免大量请求同时打到数据库。
     */
    public void setWithLogicalExpire(String key, Object value, Long time, TimeUnit unit) {
        RedisData redisData = new RedisData();
        redisData.setData(value);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(unit.toSeconds(time)));
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(redisData));
    }

    /**
     * 缓存穿透：先查缓存，查不到再查数据库；数据库也没有就缓存空值，防止反复穿透。
     *
     * @param keyPrefix  key 前缀，例如 "cache:shop:"
     * @param id         业务 id
     * @param type       返回类型
     * @param dbFallback 数据库查询函数
     * @param time       缓存 TTL
     * @param unit       TTL 单位
     */
    public <R, ID> R queryWithPassThrough(String keyPrefix, ID id, Class<R> type,
                                          Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        String key = keyPrefix + id;

        String json = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isNotBlank(json)) {
            return JSONUtil.toBean(json, type);
        }
        // 空字符串代表：之前查过，数据库里确实不存在
        if (json != null) {
            return null;
        }

        R r = dbFallback.apply(id);
        if (r == null) {
            // 注意：这里必须用当前 key，不能写死某个业务前缀
            stringRedisTemplate.opsForValue().set(key, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
            return null;
        }

        set(key, r, time, unit);
        return r;
    }

    /**
     * 缓存击穿：逻辑过期方案。
     * 请求永远能立刻拿到旧数据；只有抢到锁的那个线程去后台重建缓存，不阻塞其他请求。
     */
    public <R, ID> R queryWithLogicalExpire(String keyPrefix, ID id, Class<R> type,
                                            Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        String key = keyPrefix + id;

        String json = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isBlank(json)) {
            return null;
        }

        RedisData redisData = JSONUtil.toBean(json, RedisData.class);
        R r = JSONUtil.toBean((JSONObject) redisData.getData(), type);

        // 还没到逻辑过期时间，直接返回
        if (redisData.getExpireTime().isAfter(LocalDateTime.now())) {
            return r;
        }

        // 已逻辑过期：尝试抢锁，抢到就异步重建；抢不到就直接返回旧数据
        String lockKey = "lock:cache:" + key;
        String token = UUID.randomUUID().toString();
        if (tryLock(lockKey, token)) {
            CACHE_REBUILD_EXECUTOR.submit(() -> {
                try {
                    R fresh = dbFallback.apply(id);
                    if (fresh == null) {
                        // 数据已被删除，直接清掉缓存，避免继续返回旧值
                        stringRedisTemplate.delete(key);
                    } else {
                        // 关键修复：重建时必须写“逻辑过期”结构，而不是普通 TTL
                        setWithLogicalExpire(key, fresh, time, unit);
                    }
                } catch (Exception e) {
                    log.error("缓存重建失败, key={}", key, e);
                } finally {
                    unlock(lockKey, token);
                }
            });
        }
        return r;
    }

    private boolean tryLock(String key, String token) {
        Boolean flag = stringRedisTemplate.opsForValue()
                .setIfAbsent(key, token, LOCK_EXPIRE_SECONDS, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag);
    }

    private void unlock(String key, String token) {
        stringRedisTemplate.execute(UNLOCK_SCRIPT, Collections.singletonList(key), token);
    }

    @PreDestroy
    public void destroy() {
        CACHE_REBUILD_EXECUTOR.shutdown();
    }
}
