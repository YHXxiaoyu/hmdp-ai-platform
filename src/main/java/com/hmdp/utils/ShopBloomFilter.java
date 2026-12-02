package com.hmdp.utils;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.hmdp.common.constant.RedisConstants;
import com.hmdp.domain.po.Shop;
import com.hmdp.mapper.ShopMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 店铺 id 布隆过滤器：缓存穿透的第一道闸。
 *
 * 布隆过滤器的特点：说"不存在"一定准确，说"存在"有 1% 左右的误判。
 * 所以它只能拦「肯定查不到」的请求，误判的请求继续往下走缓存空值兜底。
 *
 * 数据在 Redis 里，重启不会丢；每次启动重建一遍（重复 add 是幂等的）。
 */
@Component
@Slf4j
public class ShopBloomFilter implements ApplicationRunner {

    /** 预计店铺数量：决定位数组大小，留 10 倍余量 */
    private static final long EXPECTED_INSERTIONS = 100_000L;
    /** 可接受的误判率 */
    private static final double FALSE_POSITIVE_RATE = 0.01;

    @Resource
    private RedissonClient redissonClient;

    @Resource
    private ShopMapper shopMapper;

    private RBloomFilter<Long> filter;

    /** Redis 不可用时置 false，降级为全部放行，由空值缓存兜底 */
    private volatile boolean ready = false;

    /** 应用启动完成后执行，保证建好过滤器再对外服务 */
    @Override
    public void run(ApplicationArguments args) {
        refresh();
    }

    /** 从数据库全量重建过滤器（幂等） */
    public synchronized void refresh() {
        try {
            filter = redissonClient.getBloomFilter(RedisConstants.SHOP_BLOOM_KEY);
            filter.tryInit(EXPECTED_INSERTIONS, FALSE_POSITIVE_RATE);

            List<Long> ids = shopMapper.selectList(
                            Wrappers.<Shop>lambdaQuery().select(Shop::getId))
                    .stream()
                    .map(Shop::getId)
                    .toList();
            ids.forEach(filter::add);

            ready = true;
            log.info("布隆过滤器预热完成: key={}, 已写入 {} 个店铺 id",
                    RedisConstants.SHOP_BLOOM_KEY, ids.size());
        } catch (Exception e) {
            ready = false;
            log.error("布隆过滤器初始化失败，降级为全部放行", e);
        }
    }

    /** true = 可能存在（有误判）；false = 一定不存在 */
    public boolean mightContain(Long id) {
        if (!ready || id == null) {
            return true;
        }
        try {
            return filter.contains(id);
        } catch (Exception e) {
            log.warn("布隆过滤器查询失败，按可能存在处理: id={}", id, e);
            return true;
        }
    }

    /** 新增店铺后调用 */
    public void add(Long id) {
        if (!ready || id == null) {
            return;
        }
        try {
            filter.add(id);
        } catch (Exception e) {
            log.warn("写入布隆过滤器失败: id={}", id, e);
        }
    }
}