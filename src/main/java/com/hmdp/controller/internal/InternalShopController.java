package com.hmdp.controller.internal;

import com.hmdp.common.Result;
import com.hmdp.service.IShopService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内部店铺接口：只给 Python 侧读业务数据用，浏览器访问不到（被 InternalTokenInterceptor 挡住）。
 *
 * 走的是 queryById，复用 Phase 0 修好的缓存穿透 / 缓存击穿逻辑。
 */
@RestController
@RequestMapping("/internal/v1")
public class InternalShopController {

    @Resource
    private IShopService shopService;

    @GetMapping("/shop/{id}")
    public Result queryShop(@PathVariable("id") Long id) {
        return shopService.queryById(id);
    }
}