package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.domain.po.Voucher;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface VoucherMapper extends BaseMapper<Voucher> {

    /** 用户端：只看上架中的券 */
    List<Voucher> queryVoucherOfShop(@Param("shopId") Long shopId);

    /** 商家端：包含已下架的券 */
    List<Voucher> queryAllVoucherOfShop(@Param("shopId") Long shopId);
}