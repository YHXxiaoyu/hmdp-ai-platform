package com.hmdp.utils;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import com.hmdp.common.constant.RedisConstants;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * 两级缓存：L1 Caffeine（进程内）+ L2 Redis（跨进程共享）。
 *
 * 一次读取的顺序：
 *   1. L1 命中直接返回（纳秒级，不打网络）
 *   2. L2 命中回填 L1 再返回
 *   3. 都没命中 → 加分布式锁 → 双重检查 → 查库 → 同时写 L1 和 L2
 *
 * 几个细节：
 * - 空值标记：数据库查不到时写 "__NULL__"，防止恶意 id 反复穿透
 * - 随机 TTL：基础时长 + 0~20% 抖动，避免大批 key 同时过期造成雪崩
 * - 分布式锁：同一个 key 只放一个线程查库，其余线程拿不到锁就再读一次 L2
 * - 多实例失效：本实例清 L1 + L2 后，通过 Redis 发布订阅通知其他实例清 L1，
 *   否则别的实例要等 L1 自然过期（默认 5 分钟）才能看到新数据
 *
 * 使用约定：prefix 以冒号结尾（如 "cache:shop:"），最终 Redis key = prefix + key。
 */
@Component
@Slf4j
public class TwoLevelCache {

    /** Redis 里的空值标记：表示“查过数据库，确实不存在” */
    private static final String NULL_MARK = "__NULL__";
    /** L1 里的空值占位对象（Caffeine 不允许存 null） */
    private static final Object NULL_OBJECT = new Object();
    /** L2 未命中标记，用来和“命中空值”区分 */
    private static final Object MISS = new Object();

    /** 空值在 Redis 里的最长存活时间，防止恶意 id 把内存占满 */
    private static final long NULL_TTL_SECONDS = 120L;
    /** 抢锁最多等 1 秒，拿不到就再读一次 L2，避免请求被锁拖死 */
    private static final long LOCK_WAIT_SECONDS = 1L;
    /** 锁租期 30 秒：持锁线程崩溃后锁会自动释放，不会永久死锁 */
    private static final long LOCK_LEASE_SECONDS = 30L;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private RedissonClient redissonClient;

    /** L1 的过期时间（秒），比 L2 短，保证最终能感知到别处的更新 */
    @Value("${cache.l1.ttl-seconds:300}")
    private long l1TtlSeconds;

    /** 每个 L1 缓存最多放多少条，防止本地内存无限增长 */
    @Value("${cache.l1.max-size:10000}")
    private long l1MaxSize;

    /** 是否通过 Redis 发布订阅广播 L1 失效；单机调试可关掉 */
    @Value("${cache.l1.broadcast-enabled:true}")
    private boolean broadcastEnabled;

    /** 每个业务缓存一个独立的 Caffeine 实例，命中率可以分开统计 */
    private final Map<String, Cache<String, Object>> localCaches = new ConcurrentHashMap<>();

    // ==================== 对外 API ====================

    /**
     * 读取缓存，未命中时用 loader 回源。
     *
     * @param prefix     key 前缀，必须以冒号结尾，例如 "cache:shop:"
     * @param key        业务 key，例如 "1"
     * @param type       返回类型，例如 Shop.class
     * @param ttlSeconds Redis 缓存时长（秒），实际写入会加随机抖动
     * @param loader     数据库查询函数，返回 null 表示数据不存在
     */
    public <T> T get(String prefix, String key, Class<T> type, long ttlSeconds, Supplier<T> loader) {
        return getInternal(prefix, key, json -> objectMapper.readValue(json, type), ttlSeconds, loader);
    }

    /** 同上，支持 List<ShopType> 这种泛型返回值 */
    public <T> T get(String prefix, String key, TypeReference<T> type, long ttlSeconds, Supplier<T> loader) {
        return getInternal(prefix, key, json -> objectMapper.readValue(json, type), ttlSeconds, loader);
    }

    /**
     * 写操作之后调用：清本实例 L1、删 L2，再广播给其他实例清 L1。
     */
    public void evict(String prefix, String key) {
        evictLocal(prefix, key);
        stringRedisTemplate.delete(prefix + key);
        publishEvict(prefix, key);
    }

    /**
     * 只清本实例的 L1。
     * 给广播订阅者调用，不能在这里再次发布，否则会无限循环。
     */
    public void evictLocal(String prefix, String key) {
        Cache<String, Object> l1 = localCaches.get(prefix);
        if (l1 != null) {
            l1.invalidate(key);
        }
    }

    /** 给运维接口用：看每个缓存的 L1 命中率 */
    public Map<String, Object> stats() {
        Map<String, Object> result = new LinkedHashMap<>();
        localCaches.forEach((name, cache) -> {
            CacheStats s = cache.stats();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("hitCount", s.hitCount());
            item.put("missCount", s.missCount());
            item.put("hitRate", String.format("%.2f%%", s.hitRate() * 100));
            item.put("evictionCount", s.evictionCount());
            result.put(name, item);
        });
        return result;
    }

    // ==================== 内部实现 ====================

    @SuppressWarnings("unchecked")
    private <T> T getInternal(String prefix, String key, JsonReader reader,
                              long ttlSeconds, Supplier<T> loader) {
        String redisKey = prefix + key;
        Cache<String, Object> l1 = localCaches.computeIfAbsent(prefix, this::createLocalCache);

        // 1. L1：进程内，最快的一层
        Object local = l1.getIfPresent(key);
        if (local != null) {
            return local == NULL_OBJECT ? null : (T) local;
        }

        // 2. L2：Redis
        Object l2 = readL2(redisKey, key, l1, reader);
        if (l2 != MISS) {
            return l2 == NULL_OBJECT ? null : (T) l2;
        }

        // 3. 回源前先抢锁，保证同一个 key 只有一个线程查库
        RLock lock = redissonClient.getLock("lock:cache:" + redisKey);
        boolean locked = false;
        try {
            locked = lock.tryLock(LOCK_WAIT_SECONDS, LOCK_LEASE_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        // 没抢到锁：说明别的线程正在重建，再读一次 L2；还没有就直接查库（不写缓存）
        if (!locked) {
            Object retry = readL2(redisKey, key, l1, reader);
            if (retry != MISS) {
                return retry == NULL_OBJECT ? null : (T) retry;
            }
            return loader.get();
        }

        try {
            // 双重检查：拿到锁之前可能已经有人建好了
            Object again = l1.getIfPresent(key);
            if (again != null) {
                return again == NULL_OBJECT ? null : (T) again;
            }
            Object retry = readL2(redisKey, key, l1, reader);
            if (retry != MISS) {
                return retry == NULL_OBJECT ? null : (T) retry;
            }

            // 真正的回源
            T value = loader.get();
            writeBoth(redisKey, key, l1, value, ttlSeconds);
            return value;
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 读 L2 并回填 L1。
     * 返回 MISS 表示 Redis 没有这条数据；返回 NULL_OBJECT 表示"确实不存在"。
     */
    @SuppressWarnings("unchecked")
    private Object readL2(String redisKey, String key, Cache<String, Object> l1, JsonReader reader) {
        String json = stringRedisTemplate.opsForValue().get(redisKey);
        if (json == null) {
            return MISS;
        }
        if (NULL_MARK.equals(json)) {
            l1.put(key, NULL_OBJECT);
            return NULL_OBJECT;
        }
        try {
            Object value = reader.read(json);
            l1.put(key, value);
            return value;
        } catch (Exception e) {
            // 缓存结构变了或写了脏数据：删掉按未命中处理，不能让坏数据一直报错
            log.warn("L2 缓存反序列化失败，已删除脏数据: key={}", redisKey, e);
            stringRedisTemplate.delete(redisKey);
            return MISS;
        }
    }

    /** 同时写 L1 和 L2；value 为 null 时写空值标记 */
    private void writeBoth(String redisKey, String key, Cache<String, Object> l1,
                           Object value, long ttlSeconds) {
        if (value == null) {
            l1.put(key, NULL_OBJECT);
            stringRedisTemplate.opsForValue().set(redisKey, NULL_MARK,
                    Math.min(ttlSeconds, NULL_TTL_SECONDS), TimeUnit.SECONDS);
            return;
        }

        l1.put(key, value);

        // 随机 TTL：基础时长 + 0~20% 抖动
        long jitter = Math.max(1L, (long) (ttlSeconds * 0.2));
        long realTtl = ttlSeconds + ThreadLocalRandom.current().nextLong(jitter + 1);

        try {
            String json = objectMapper.writeValueAsString(value);
            stringRedisTemplate.opsForValue().set(redisKey, json, realTtl, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.error("写 L2 缓存失败，回滚 L1: key={}", redisKey, e);
            l1.invalidate(key);
        }
    }

    /** 广播失效消息：其他实例收到后只清 L1，不再继续广播 */
    private void publishEvict(String prefix, String key) {
        if (!broadcastEnabled) {
            return;
        }
        try {
            String body = objectMapper.writeValueAsString(
                    Map.of("prefix", prefix, "key", key));
            stringRedisTemplate.convertAndSend(RedisConstants.CACHE_EVICT_TOPIC, body);
        } catch (Exception e) {
            // 广播失败不能让业务失败：本实例和 L2 已经清理，
            // 其他实例最坏情况是等 L1 自然过期
            log.warn("缓存失效广播失败: {}{}", prefix, key, e);
        }
    }

    private Cache<String, Object> createLocalCache(String name) {
        log.info("创建 L1 缓存: name={}, maxSize={}, ttl={}s", name, l1MaxSize, l1TtlSeconds);
        return Caffeine.newBuilder()
                .maximumSize(l1MaxSize)
                .expireAfterWrite(Duration.ofSeconds(l1TtlSeconds))
                .recordStats()
                .build();
    }

    /** 把 JSON 反序列化成目标类型，抛异常交给 readL2 统一处理 */
    @FunctionalInterface
    private interface JsonReader {
        Object read(String json) throws Exception;
    }
}