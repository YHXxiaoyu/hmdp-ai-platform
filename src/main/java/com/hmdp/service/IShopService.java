package com.hmdp.service;

import com.hmdp.common.Result;
import com.hmdp.domain.po.Shop;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IShopService extends IService<Shop> {

    /**
     * 根据id查询商铺信息
     * @param id 商铺id
     * @return 商铺信息
     */
    Result queryById(Long id);

    /**
     * 更新商铺信息
     * @param shop 商铺信息
     * @return 更新结果
     */
    Result update(Shop shop);

    /**
     * 根据类型查询商铺信息
     * @param typeId 商铺类型
     * @param current 页码
     * @return 商铺信息
     */
    Result queryShopByType(Integer typeId, Integer current, Double x, Double y,
                           String sort, Integer radius);

    /**
     * 附近地图：按半径一次返回一批店铺（带坐标和距离），不分页。
     * 地图一次展示的点位有限，前端只画这一批。
     */
    Result queryShopsForMap(Integer typeId, Double x, Double y, Integer radius, Integer limit);

    /** 商家开店：创建成功后 owner_id 就是当前用户 */
    Result createShop(Shop shop);

    /** 商家营业 / 停业：status=1 营业，status=2 停业 */
    Result changeStatus(Long shopId, Integer status);

}
