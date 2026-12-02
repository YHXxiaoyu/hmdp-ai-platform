package com.hmdp.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.type.TypeReference;
import com.hmdp.domain.po.ShopType;
import com.hmdp.mapper.ShopTypeMapper;
import com.hmdp.service.IShopTypeService;
import com.hmdp.utils.TwoLevelCache;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

import static com.hmdp.common.constant.RedisConstants.CACHE_SHOP_TYPE_TTL_SECONDS;
import static com.hmdp.common.constant.RedisConstants.SHOP_TYPE;

@Service
public class ShopTypeServiceImpl extends ServiceImpl<ShopTypeMapper, ShopType> implements IShopTypeService {

    @Resource
    private TwoLevelCache twoLevelCache;

    /**
     * 店铺类型：低频变更、高频读取，是最适合两级缓存的场景。
     * key 用空串，保持原来的 Redis key 不变（shop:type:）。
     */
    @Override
    public List<ShopType> queryType() {
        return twoLevelCache.get(SHOP_TYPE, "", new TypeReference<List<ShopType>>() {
                }, CACHE_SHOP_TYPE_TTL_SECONDS,
                () -> {
                    List<ShopType> list = query().orderByAsc("sort").list();
                    return list == null ? Collections.emptyList() : list;
                });
    }
}