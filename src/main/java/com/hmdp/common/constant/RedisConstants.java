package com.hmdp.common.constant;


public class RedisConstants {
    public static final String LOGIN_CODE_KEY = "login:code:";
    public static final Long LOGIN_CODE_TTL = 2L;
    public static final String LOGIN_USER_KEY = "login:token:";
    public static final Long LOGIN_USER_TTL = 36000L;

    public static final Long CACHE_NULL_TTL = 2L;

    public static final Long CACHE_SHOP_TTL = 30L;
    public static final String CACHE_SHOP_KEY = "cache:shop:";
    /** 多实例 L1 失效广播频道 */
    public static final String CACHE_EVICT_TOPIC = "cache:evict";

    public static final String LOCK_SHOP_KEY = "lock:shop:";
    public static final Long LOCK_SHOP_TTL = 10L;

    public static final String SECKILL_STOCK_KEY = "seckill:stock:";
    public static final String BLOG_LIKED_KEY = "blog:liked:";
    public static final String FEED_KEY = "feed:";
    public static final String SHOP_GEO_KEY = "shop:geo:";
    public static final String USER_SIGN_KEY = "sign:";
    public static final String SHOP_TYPE = "shop:type:";
    public static final String SECKILL_ORDER_KEY = "seckill:order:";
    /** 秒杀发件箱：Lua 扣库存时原子写入，relay 线程负责转发到 RabbitMQ */
    public static final String SECKILL_OUTBOX_KEY = "seckill:outbox";
    /** 店铺缓存 TTL（秒）：Redis 层会再叠加 0~20% 随机抖动 */
    public static final long CACHE_SHOP_TTL_SECONDS = 30L * 60;
    /** 店铺类型缓存 TTL（秒）：类型是低频变更数据，缓存久一点 */
    public static final long CACHE_SHOP_TYPE_TTL_SECONDS = 60L * 60;
    /** 布隆过滤器 key：店铺 id 预检，防缓存穿透 */
    public static final String SHOP_BLOOM_KEY = "bloom:shop";
}