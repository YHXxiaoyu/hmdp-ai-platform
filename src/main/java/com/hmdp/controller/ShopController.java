package com.hmdp.controller;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hmdp.common.Result;
import com.hmdp.common.constant.SystemConstants;
import com.hmdp.domain.po.Shop;
import com.hmdp.service.IShopSearchService;
import com.hmdp.service.IShopService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户端：店铺查询。
 *
 * 写操作已经全部挪到 /merchant/shop（要登录 + 校验店主），
 * 这里只保留只读接口。
 */
@RestController
@RequestMapping("/shop")
public class ShopController {

    @Resource
    private IShopService shopService;

    @Resource
    private IShopSearchService shopSearchService;

    /** 根据 id 查询店铺详情 */
    @GetMapping("/{id}")
    public Result queryShopById(@PathVariable("id") Long id) {
        return shopService.queryById(id);
    }

    /** 根据类型分页查询（只返回营业中的店） */
    @GetMapping("/of/type")
    public Result queryShopByType(
            @RequestParam("typeId") Integer typeId,
            @RequestParam(value = "current", defaultValue = "1") Integer current,
            @RequestParam(value = "x", required = false) Double x,
            @RequestParam(value = "y", required = false) Double y,
            @RequestParam(value = "sort", defaultValue = "default") String sort,
            @RequestParam(value = "radius", defaultValue = "5000") Integer radius) {
        return shopService.queryShopByType(typeId, current, x, y, sort, radius);
    }

    /** 附近地图：一次返回半径内的一批店铺，带坐标和距离 */
    @GetMapping("/nearby-map")
    public Result nearbyMap(
            @RequestParam(value = "typeId", defaultValue = "1") Integer typeId,
            @RequestParam(value = "x", required = false) Double x,
            @RequestParam(value = "y", required = false) Double y,
            @RequestParam(value = "radius", defaultValue = "5000") Integer radius,
            @RequestParam(value = "limit", defaultValue = "50") Integer limit) {
        return shopService.queryShopsForMap(typeId, x, y, radius, limit);
    }

    /** 根据名称关键字分页查询（只返回营业中的店） */
    @GetMapping("/of/name")
    public Result queryShopByName(
            @RequestParam(value = "name", required = false) String name,
            @RequestParam(value = "current", defaultValue = "1") Integer current) {
        Page<Shop> page = shopService.query()
                .like(StrUtil.isNotBlank(name), "name", name)
                .eq("status", 1)
                .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        return Result.ok(page.getRecords());
    }

    /** AI 自然语言搜索：一句话找店 */
    @GetMapping("/ai-search")
    public Result aiSearch(@RequestParam("q") String q) {
        return shopSearchService.aiSearch(q);
    }
}