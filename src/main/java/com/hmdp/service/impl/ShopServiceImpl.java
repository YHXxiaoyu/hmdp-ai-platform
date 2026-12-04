package com.hmdp.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.common.Result;
import com.hmdp.common.constant.SystemConstants;
import com.hmdp.common.exception.BizException;
import com.hmdp.common.exception.ErrorCode;
import com.hmdp.domain.po.Shop;
import com.hmdp.mapper.ShopMapper;
import com.hmdp.service.IShopService;
import com.hmdp.utils.ShopBloomFilter;
import com.hmdp.utils.TwoLevelCache;
import jakarta.annotation.Resource;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.hmdp.common.constant.RedisConstants.CACHE_SHOP_KEY;
import static com.hmdp.common.constant.RedisConstants.CACHE_SHOP_TTL_SECONDS;
import static com.hmdp.common.constant.RedisConstants.SHOP_GEO_KEY;

@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private TwoLevelCache twoLevelCache;

    @Resource
    private ShopBloomFilter shopBloomFilter;

    /**
     * 根据 id 查询商铺（用户端）。
     * 停业的店铺对外表现为"不存在"，用专门的错误码区分。
     */
    @Override
    public Result queryById(Long id) {
        if (id == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "店铺id不能为空");
        }
        if (!shopBloomFilter.mightContain(id)) {
            throw new BizException(ErrorCode.SHOP_NOT_FOUND);
        }

        Shop shop = twoLevelCache.get(CACHE_SHOP_KEY, String.valueOf(id), Shop.class,
                CACHE_SHOP_TTL_SECONDS, () -> getById(id));

        if (shop == null) {
            throw new BizException(ErrorCode.SHOP_NOT_FOUND);
        }
        // status 为空说明命中的是加字段之前写进 Redis 的旧缓存，按营业处理
        if (Integer.valueOf(2).equals(shop.getStatus())) {
            throw new BizException(ErrorCode.SHOP_CLOSED);
        }
        return Result.ok(shop);
    }

    /**
     * 新增店铺：落库后把 id 加进布隆过滤器，
     * 否则新店铺会被过滤器当成"不存在"直接拦掉。
     */
    @Override
    public boolean save(Shop shop) {
        boolean saved = super.save(shop);
        if (saved) {
            shopBloomFilter.add(shop.getId());
        }
        return saved;
    }

    /**
     * 商家开店。
     * owner_id 由 Controller 从登录态写入，这里只负责校验和补默认值。
     */
    @Override
    public Result createShop(Shop shop) {
        validateNewShop(shop);

        shop.setId(null);
        shop.setStatus(1);
        shop.setSold(0);
        shop.setComments(0);
        // 新店还没评价，评分置 0；有评价后再由系统更新
        shop.setScore(0);
        if (StrUtil.isBlank(shop.getImages())) {
            shop.setImages("");
        }

        save(shop);
        return Result.ok(shop.getId());
    }

    /**
     * 营业 / 停业。
     * 只改状态，不删数据：券、预约、订单都还引用着这家店。
     */
    @Override
    @Transactional
    public Result changeStatus(Long shopId, Integer status) {
        if (status == null || (status != 1 && status != 2)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "status 只能是 1（营业）或 2（停业）");
        }
        Shop shop = getById(shopId);
        if (shop == null) {
            throw new BizException(ErrorCode.SHOP_NOT_FOUND);
        }
        update().set("status", status).eq("id", shopId).update();
        twoLevelCache.evict(CACHE_SHOP_KEY, String.valueOf(shopId));
        return Result.ok();
    }

    /**
     * 更新商铺：先改库，再同时清 L1 和 L2。
     */
    @Override
    @Transactional
    public Result update(Shop shop) {
        Long id = shop.getId();
        if (id == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "店铺id不能为空");
        }
        updateById(shop);
        twoLevelCache.evict(CACHE_SHOP_KEY, String.valueOf(id));
        return Result.ok();
    }

    /**
     * 按类型分页查商铺；带坐标时走 Redis GEO 距离排序。
     * 两种分支都只返回营业中的店铺。
     */
    @Override
    public Result queryShopByType(Integer typeId, Integer current, Double x, Double y,
                                  String sort, Integer radius) {
        int pageSize = SystemConstants.DEFAULT_PAGE_SIZE;

        // 1. 带坐标：走 Redis GEO，按真实距离排序
        // 附近页默认 5 公里；分类页选「距离最近」时传 50 公里，避免跨城查不到
        if (x != null && y != null) {
            int from = (current - 1) * pageSize;
            int end = current * pageSize;
            int range = radius == null || radius <= 0 ? 5000 : radius;

            String key = SHOP_GEO_KEY + typeId;
            GeoResults<RedisGeoCommands.GeoLocation<String>> results = stringRedisTemplate.opsForGeo()
                    .search(
                            key,
                            GeoReference.fromCoordinate(x, y),
                            new Distance(range),
                            RedisGeoCommands.GeoRadiusCommandArgs.newGeoSearchArgs()
                                    .includeDistance()
                                    .limit(end)
                    );
            if (results == null) {
                return Result.ok(Collections.emptyList());
            }

            // 2. 在内存里做分页
            List<GeoResult<RedisGeoCommands.GeoLocation<String>>> list = results.getContent();
            if (list.size() <= from) {
                return Result.ok(Collections.emptyList());
            }

            List<Long> ids = new ArrayList<>(list.size());
            Map<String, Distance> distanceMap = new HashMap<>(list.size());
            list.stream().skip(from).forEach(result -> {
                String shopIdStr = result.getContent().getName();
                ids.add(Long.valueOf(shopIdStr));
                distanceMap.put(shopIdStr, result.getDistance());
            });

            // 3. 按 GEO 返回的顺序查详情，停业的过滤掉
            String idStr = StrUtil.join(",", ids);
            List<Shop> shops = query().in("id", ids)
                    .eq("status", 1)
                    .last("ORDER BY FIELD(id, " + idStr + ")")
                    .list();
            for (Shop shop : shops) {
                Distance distance = distanceMap.get(shop.getId().toString());
                if (distance != null) {
                    shop.setDistance(distance.getValue());
                }
            }
            return Result.ok(shops);
        }

        // 4. 不带坐标：按用户选的排序走 SQL
        var chain = query()
                .eq("type_id", typeId)
                .eq("status", 1);
        if ("score".equals(sort)) {
            chain.orderByDesc("score").orderByDesc("sold");
        } else if ("price".equals(sort)) {
            chain.orderByAsc("avg_price");
        } else {
            // 智能排序：先看销量，销量相同再看评分
            chain.orderByDesc("sold").orderByDesc("score");
        }
        Page<Shop> page = chain.page(new Page<>(current, pageSize));
        return Result.ok(page.getRecords());
    }

    /**
     * 附近地图。
     *
     * 和列表接口的区别：不分页，一次给够画图用的点位（默认 50 个，最多 100 个），
     * 每个点位都带 GEO 算出来的距离，前端直接画在地图上。
     */
    @Override
    public Result queryShopsForMap(Integer typeId, Double x, Double y, Integer radius, Integer limit) {
        int max = limit == null || limit <= 0 ? 50 : Math.min(limit, 100);
        int type = typeId == null ? 1 : typeId;

        // 没拿到定位：退回该类型下评分最高的一批，保证地图上不是空的
        if (x == null || y == null) {
            return Result.ok(query()
                    .eq("type_id", type)
                    .eq("status", 1)
                    .orderByDesc("score")
                    .last("LIMIT " + max)
                    .list());
        }

        int range = radius == null || radius <= 0 ? 5000 : radius;
        GeoResults<RedisGeoCommands.GeoLocation<String>> results = stringRedisTemplate.opsForGeo()
                .search(
                        SHOP_GEO_KEY + type,
                        GeoReference.fromCoordinate(x, y),
                        new Distance(range),
                        RedisGeoCommands.GeoRadiusCommandArgs.newGeoSearchArgs()
                                .includeDistance()
                                .limit(max)
                );
        if (results == null || results.getContent().isEmpty()) {
            return Result.ok(Collections.emptyList());
        }

        List<Long> ids = new ArrayList<>(results.getContent().size());
        Map<String, Distance> distanceMap = new HashMap<>(results.getContent().size());
        for (GeoResult<RedisGeoCommands.GeoLocation<String>> result : results.getContent()) {
            String shopIdStr = result.getContent().getName();
            ids.add(Long.valueOf(shopIdStr));
            distanceMap.put(shopIdStr, result.getDistance());
        }

        List<Shop> shops = query().in("id", ids)
                .eq("status", 1)
                .isNotNull("x")
                .isNotNull("y")
                .last("ORDER BY FIELD(id, " + StrUtil.join(",", ids) + ")")
                .list();
        for (Shop shop : shops) {
            Distance distance = distanceMap.get(shop.getId().toString());
            if (distance != null) {
                shop.setDistance(distance.getValue());
            }
        }
        return Result.ok(shops);
    }

    /** 开店必填项：没有这些信息，用户根本找不到这家店 */
    private void validateNewShop(Shop shop) {
        if (shop == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "店铺信息不能为空");
        }
        if (StrUtil.isBlank(shop.getName())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "店铺名称不能为空");
        }
        if (shop.getTypeId() == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "店铺类型不能为空");
        }
        if (StrUtil.isBlank(shop.getAddress())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "店铺地址不能为空");
        }
        if (shop.getX() == null || shop.getY() == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "店铺坐标不能为空");
        }
    }
}