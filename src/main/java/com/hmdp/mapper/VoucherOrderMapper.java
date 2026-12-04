package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.domain.po.VoucherOrder;
import com.hmdp.domain.vo.DailyStatVO;
import com.hmdp.domain.vo.TopVoucherVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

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

    /** 按天统计营业额和订单量（只算已支付/已核销），趋势图用 */
    @Select("""
            SELECT DATE_FORMAT(o.pay_time, '%Y-%m-%d') AS day,
                   COUNT(*) AS orders,
                   COALESCE(SUM(v.pay_value), 0) AS revenue
            FROM tb_voucher_order o
            JOIN tb_voucher v ON o.voucher_id = v.id
            WHERE v.shop_id = #{shopId}
              AND o.status IN (2, 3)
              AND o.pay_time >= #{start}
            GROUP BY DATE_FORMAT(o.pay_time, '%Y-%m-%d')
            ORDER BY day
            """)
    List<DailyStatVO> dailyStats(@Param("shopId") Long shopId,
                                 @Param("start") LocalDateTime start);

    /** 统计区间内的有效订单数（已支付 + 已核销） */
    @Select("""
            SELECT COUNT(*)
            FROM tb_voucher_order o
            JOIN tb_voucher v ON o.voucher_id = v.id
            WHERE v.shop_id = #{shopId} AND o.status IN (2, 3) AND o.pay_time >= #{start}
            """)
    long countPaidSince(@Param("shopId") Long shopId,
                        @Param("start") LocalDateTime start);

    /** 区间内核销数 */
    @Select("""
            SELECT COUNT(*)
            FROM tb_voucher_order o
            JOIN tb_voucher v ON o.voucher_id = v.id
            WHERE v.shop_id = #{shopId} AND o.status = 3 AND o.use_time >= #{start}
            """)
    long countRedeemedSince(@Param("shopId") Long shopId,
                            @Param("start") LocalDateTime start);

    /** 区间内退款数（退款中 + 已退款） */
    @Select("""
            SELECT COUNT(*)
            FROM tb_voucher_order o
            JOIN tb_voucher v ON o.voucher_id = v.id
            WHERE v.shop_id = #{shopId} AND o.status IN (5, 6) AND o.refund_time >= #{start}
            """)
    long countRefundedSince(@Param("shopId") Long shopId,
                            @Param("start") LocalDateTime start);

    /** 区间内还在等支付的订单 */
    @Select("""
            SELECT COUNT(*)
            FROM tb_voucher_order o
            JOIN tb_voucher v ON o.voucher_id = v.id
            WHERE v.shop_id = #{shopId} AND o.status = 1 AND o.create_time >= #{start}
            """)
    long countPendingPaySince(@Param("shopId") Long shopId,
                              @Param("start") LocalDateTime start);

    /** 热销券 Top5 */
    @Select("""
            SELECT v.id AS voucherId, v.title AS title,
                   COUNT(*) AS orders, COALESCE(SUM(v.pay_value), 0) AS revenue
            FROM tb_voucher_order o
            JOIN tb_voucher v ON o.voucher_id = v.id
            WHERE v.shop_id = #{shopId} AND o.status IN (2, 3) AND o.pay_time >= #{start}
            GROUP BY v.id, v.title
            ORDER BY orders DESC
            LIMIT 5
            """)
    List<TopVoucherVO> topVouchers(@Param("shopId") Long shopId,
                                   @Param("start") LocalDateTime start);
}