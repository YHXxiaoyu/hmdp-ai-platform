package com.hmdp.job;

import com.hmdp.common.constant.RedisConstants;
import com.hmdp.domain.po.SeckillVoucher;
import com.hmdp.domain.po.VoucherOrder;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.service.impl.VoucherOrderServiceImpl;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 秒杀对账任务。
 *
 * 兜两件事：
 * 1. 超时补偿：延迟消息万一丢了（relay 崩了、机房抖动），
 *    这里按「下单超过 15 分钟且仍未支付」兜底取消。
 * 2. 库存对账：Redis 库存和数据库库存不一致时告警，交给人工处理。
 *
 * 注意：库存比对是"提示性"的。订单异步落库期间，
 * Redis 已经扣了而 DB 还没扣，短暂不一致是正常的，
 * 所以这里只打 WARN，不自动修复——自动改库存比人工核对更危险。
 */
@Component
@Slf4j
public class OrderReconcileJob {

    /** 超过这个时长仍未支付，就该取消 */
    private static final int TIMEOUT_MINUTES = 15;

    @Resource
    private IVoucherOrderService orderService;
    @Resource
    private ISeckillVoucherService seckillVoucherService;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /** 启动 30 秒后开始，之后每分钟跑一次 */
    @Scheduled(initialDelay = 30_000, fixedDelay = 60_000)
    public void reconcile() {
        compensateTimeoutOrders();
        compareStock();
    }

    private void compensateTimeoutOrders() {
        LocalDateTime deadline = LocalDateTime.now().minusMinutes(TIMEOUT_MINUTES);
        List<VoucherOrder> stale = orderService.query()
                .eq("status", VoucherOrderServiceImpl.STATUS_UNPAID)
                .lt("create_time", deadline)
                .last("LIMIT 100")
                .list();

        for (VoucherOrder order : stale) {
            if (orderService.cancelIfUnpaid(order.getId())) {
                log.warn("对账补偿：超时订单已取消并回补库存, orderId={}, voucherId={}",
                        order.getId(), order.getVoucherId());
            }
        }
    }

    private void compareStock() {
        List<SeckillVoucher> vouchers = seckillVoucherService.list();
        for (SeckillVoucher voucher : vouchers) {
            String cached = stringRedisTemplate.opsForValue()
                    .get(RedisConstants.SECKILL_STOCK_KEY + voucher.getVoucherId());
            if (cached == null) {
                continue;
            }
            try {
                int redisStock = Integer.parseInt(cached);
                if (redisStock != voucher.getStock()) {
                    log.warn("库存不一致: voucherId={}, redis={}, db={}",
                            voucher.getVoucherId(), redisStock, voucher.getStock());
                }
            } catch (NumberFormatException e) {
                log.warn("Redis 库存值异常: voucherId={}, value={}",
                        voucher.getVoucherId(), cached);
            }
        }
    }
}