package com.hmdp.utils;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.hmdp.common.context.UserHolder;
import com.hmdp.common.exception.BizException;
import com.hmdp.common.exception.ErrorCode;
import com.hmdp.domain.dto.UserDTO;
import com.hmdp.domain.po.Shop;
import com.hmdp.mapper.ShopMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 商家身份校验。
 *
 * 这个项目里「商家」不是独立账号体系，而是：
 *     登录用户 id == 店铺的 owner_id
 *
 * 所有 /merchant/** 接口先过这一关，
 * 防止 A 商家拿着自己的 token 去改 B 商家的店。
 */
@Component
public class MerchantGuard {

    @Resource
    private ShopMapper shopMapper;

    /** 当前登录用户 id，没登录直接抛 401 */
    public Long currentUserId() {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return user.getId();
    }

    /** 校验 shopId 是当前用户经营的店，返回店铺；不是就抛 403 */
    public Shop requireOwnShop(Long shopId) {
        Long userId = currentUserId();
        if (shopId == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "shopId 不能为空");
        }
        Shop shop = shopMapper.selectById(shopId);
        if (shop == null) {
            throw new BizException(ErrorCode.SHOP_NOT_FOUND);
        }
        if (!userId.equals(shop.getOwnerId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "不是这家店的经营者");
        }
        return shop;
    }

    /** 当前用户名下的所有店铺 */
    public List<Shop> myShops() {
        Long userId = currentUserId();
        return shopMapper.selectList(Wrappers.<Shop>lambdaQuery()
                .eq(Shop::getOwnerId, userId)
                .orderByAsc(Shop::getId));
    }
}