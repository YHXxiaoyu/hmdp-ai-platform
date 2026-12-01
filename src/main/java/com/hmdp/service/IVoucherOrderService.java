package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.common.Result;
import com.hmdp.domain.dto.mq.SeckillOrderMessage;
import com.hmdp.domain.po.VoucherOrder;

public interface IVoucherOrderService extends IService<VoucherOrder> {

    /** 秒杀：只做 Redis 预扣 + 写发件箱，立即返回订单号 */
    Result seckillVoucher(Long voucherId);

    /** 消费建单消息并落库；返回 false 表示无需建单（重复或库存不足） */
    boolean createOrder(SeckillOrderMessage msg);

    /** 超时未支付则取消并回补库存；返回 false 表示已支付/已取消 */
    boolean cancelIfUnpaid(Long orderId);

    /** 支付（演示状态机用） */
    boolean payOrder(Long orderId, Long userId);
}