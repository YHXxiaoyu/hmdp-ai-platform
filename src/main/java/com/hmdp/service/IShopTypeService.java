package com.hmdp.service;

import com.hmdp.domain.po.ShopType;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IShopTypeService extends IService<ShopType> {


    /**
     * 查询店铺类型
     * @return
     */
    List<ShopType> queryType();
}
