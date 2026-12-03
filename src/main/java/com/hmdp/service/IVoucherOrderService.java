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

    /**
     * 支付成功回调：把订单从「未支付」推进到「已支付」。
     * 只有条件更新成功（原状态是未支付）才返回 true。
     */
    boolean markPaid(Long orderId, String paymentNo);

    /** 我的订单，按时间倒序分页 */
    Result myOrders(Integer current);

    /** 商家查看本店订单，可按状态筛选（2=待核销，5=退款中） */
    Result shopOrders(Long shopId, Integer status, Integer current);

    /** 商家核销：订单 2→3，记录核销时间并通知用户 */
    Result redeem(Long shopId, Long orderId);

    /** 用户申请退款：订单 2→5，通知商家处理 */
    Result applyRefund(Long orderId);

    /** 商家同意退款：订单 5→6，回补库存、支付单标记已退款 */
    Result approveRefund(Long shopId, Long orderId);

    /** 商家拒绝退款：订单 5→2，订单恢复可用 */
    Result rejectRefund(Long shopId, Long orderId);
}