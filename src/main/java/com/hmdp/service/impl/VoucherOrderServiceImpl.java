package com.hmdp.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.common.Result;
import com.hmdp.common.constant.RedisConstants;
import com.hmdp.common.context.UserHolder;
import com.hmdp.config.TraceIdFilter;
import com.hmdp.domain.dto.mq.SeckillOrderMessage;
import com.hmdp.domain.po.VoucherOrder;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.utils.RedisIdWorker;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.UUID;

/**
 * 秒杀订单服务。
 *
 * 下单链路：
 * 1. Lua 原子完成「库存校验 + 限购校验 + 扣减 + 写发件箱」
 * 2. OrderOutboxRelay 把发件箱里的消息转发到 RabbitMQ（失败重试，不丢）
 * 3. OrderCreateListener 消费落库（message_id 唯一索引保证幂等）
 * 4. 15 分钟后 OrderTimeoutListener 检查，未支付则取消并回补库存
 */
@Service
@Slf4j
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder>
        implements IVoucherOrderService {

    /** 订单状态：1 未支付，2 已支付，3 已核销，4 已取消 */
    public static final int STATUS_UNPAID = 1;
    public static final int STATUS_PAID = 2;
    public static final int STATUS_CANCELLED = 4;

    @Resource
    private ISeckillVoucherService seckillVoucherService;
    @Resource
    private RedisIdWorker redisIdWorker;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    private static final DefaultRedisScript<Long> SECKILL_SCRIPT;

    static {
        SECKILL_SCRIPT = new DefaultRedisScript<>();
        SECKILL_SCRIPT.setLocation(new ClassPathResource("seckill.lua"));
        SECKILL_SCRIPT.setResultType(Long.class);
    }

    @Override
    public Result seckillVoucher(Long voucherId) {
        Long userId = UserHolder.getUser().getId();

        long orderId = redisIdWorker.nextId("order");
        String messageId = UUID.randomUUID().toString();
        String traceId = TraceIdFilter.currentTraceId();

        Long result = stringRedisTemplate.execute(
                SECKILL_SCRIPT,
                Collections.emptyList(),
                voucherId.toString(),
                userId.toString(),
                String.valueOf(orderId),
                messageId,
                traceId == null ? "" : traceId
        );

        // Lua 约定：0 成功，1 库存不足，2 重复下单
        int code = result == null ? -1 : result.intValue();
        if (code == 1) {
            return Result.fail("库存不足！");
        }
        if (code == 2) {
            return Result.fail("请勿重复下单！");
        }
        if (code != 0) {
            return Result.fail("下单失败，请重试");
        }

        // 到这里「扣库存 + 写发件箱」已经原子完成，投递由 relay 负责
        return Result.ok(orderId);
    }

    @Override
    @Transactional
    public boolean createOrder(SeckillOrderMessage msg) {
        // 第二道幂等：同一用户对同一张券只能有一笔有效订单（已取消的不算）
        // 第一道在数据库：message_id 唯一索引，重复消息插入直接抛异常
        long exists = query()
                .eq("user_id", msg.getUserId())
                .eq("voucher_id", msg.getVoucherId())
                .ne("status", STATUS_CANCELLED)
                .count();
        if (exists > 0) {
            log.info("该用户已有有效订单，跳过: userId={}, voucherId={}",
                    msg.getUserId(), msg.getVoucherId());
            return false;
        }

        // 数据库库存兜底扣减：即使 Redis 与 DB 不一致也不会超卖
        boolean deducted = seckillVoucherService.update()
                .setSql("stock = stock - 1")
                .eq("voucher_id", msg.getVoucherId())
                .gt("stock", 0)
                .update();
        if (!deducted) {
            log.error("数据库库存不足，需对账: voucherId={}, orderId={}",
                    msg.getVoucherId(), msg.getOrderId());
            return false;
        }

        VoucherOrder order = new VoucherOrder()
                .setId(msg.getOrderId())
                .setUserId(msg.getUserId())
                .setVoucherId(msg.getVoucherId())
                .setMessageId(msg.getMessageId())
                .setPayType(1)
                .setStatus(STATUS_UNPAID)
                .setCreateTime(LocalDateTime.now());
        save(order);
        return true;
    }

    @Override
    @Transactional
    public boolean cancelIfUnpaid(Long orderId) {
        VoucherOrder order = getById(orderId);
        if (order == null || order.getStatus() == null || order.getStatus() != STATUS_UNPAID) {
            // 已支付或已取消：什么都不做，重复的超时消息是正常的
            return false;
        }

        // 带 status=1 条件更新，防止和支付操作并发时把已支付的单取消掉
        boolean updated = update()
                .set("status", STATUS_CANCELLED)
                .eq("id", orderId)
                .eq("status", STATUS_UNPAID)
                .update();
        if (!updated) {
            return false;
        }

        // 回补数据库库存
        seckillVoucherService.update()
                .setSql("stock = stock + 1")
                .eq("voucher_id", order.getVoucherId())
                .update();

        // 回补 Redis：库存 +1，并把用户移出限购集合，让他能重新下单
        stringRedisTemplate.opsForValue()
                .increment(RedisConstants.SECKILL_STOCK_KEY + order.getVoucherId());
        stringRedisTemplate.opsForSet()
                .remove(RedisConstants.SECKILL_ORDER_KEY + order.getVoucherId(),
                        order.getUserId().toString());

        log.info("订单超时已取消并回补库存: orderId={}, voucherId={}",
                orderId, order.getVoucherId());
        return true;
    }

    @Override
    @Transactional
    public boolean payOrder(Long orderId, Long userId) {
        return update()
                .set("status", STATUS_PAID)
                .set("pay_time", LocalDateTime.now())
                .eq("id", orderId)
                .eq("user_id", userId)
                .eq("status", STATUS_UNPAID)
                .update();
    }
}