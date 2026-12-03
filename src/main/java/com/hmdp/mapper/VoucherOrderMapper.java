package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.domain.po.VoucherOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * <p>
 *  Mapper 接口
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Mapper
public interface VoucherOrderMapper extends BaseMapper<VoucherOrder> {

    /** 某店铺某状态的订单数；JOIN 券表拿到 shop_id */
    @Select("""
            SELECT COUNT(*)
            FROM tb_voucher_order o
            JOIN tb_voucher v ON o.voucher_id = v.id
            WHERE v.shop_id = #{shopId} AND o.status = #{status}
            """)
    long countByShopAndStatus(@Param("shopId") Long shopId,
                              @Param("status") Integer status);

    /** 已支付 + 已核销的订单总额（分），经营分析用 */
    @Select("""
            SELECT COALESCE(SUM(v.pay_value), 0)
            FROM tb_voucher_order o
            JOIN tb_voucher v ON o.voucher_id = v.id
            WHERE v.shop_id = #{shopId} AND o.status IN (2, 3)
            """)
    long revenueByShop(@Param("shopId") Long shopId);
}