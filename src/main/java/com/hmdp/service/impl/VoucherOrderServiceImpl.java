package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.common.Result;
import com.hmdp.domain.po.VoucherOrder;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.utils.RedisIdWorker;
import com.hmdp.common.context.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * <p>
 * 秒杀订单服务实现。
 *
 * 核心流程：
 * 1. seckillVoucher 执行 Lua 脚本，在 Redis 里原子完成“库存校验 + 限购校验 + 扣减 + 发消息”
 * 2. 后台消费线程从 Redis Stream 读取订单，落库
 * 3. 用 Redisson 锁 + 数据库唯一校验做幂等，避免重复下单
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
@Slf4j
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder> implements IVoucherOrderService {

    @Resource
    private ISeckillVoucherService seckillVoucherService;
    @Resource
    private RedisIdWorker redisIdWorker;
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private RedissonClient redissonClient;

    /**
     * 注入自己（延迟代理）。
     *
     * 为什么要这样做？
     * - createVoucherOrder 上有 @Transactional，如果在同一个类里直接 this.createVoucherOrder()，
     *   事务注解不会生效（Spring AOP 只拦“外部调用”）。
     * - 之前用 AopContext.currentProxy() 存到字段里，但那个字段是在 Web 请求线程赋值的，
     *   消费线程可能先启动、拿到 null，导致 NPE。
     * - 用 @Lazy 注入自己，拿到的就是 Spring 代理，既线程安全，也不依赖 AopContext。
     */
    @Lazy
    @Autowired
    private IVoucherOrderService self;

    private static final DefaultRedisScript<Long> SECKILL_SCRIPT;

    static {
        SECKILL_SCRIPT = new DefaultRedisScript<>();
        SECKILL_SCRIPT.setLocation(new ClassPathResource("seckill.lua"));
        SECKILL_SCRIPT.setResultType(Long.class);
    }

    private static final String QUEUE_NAME = "stream.orders";
    private static final String GROUP_NAME = "g1";
    private static final String CONSUMER_NAME = "c1";

    /**
     * 单线程消费即可保证同一时刻只有一个消费者处理订单。
     * 用 daemon 线程，避免 JVM 退出时被它拖住。
     */
    private static final ExecutorService SECKILL_ORDER_EXECUTOR =
            Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "seckill-order-consumer");
                t.setDaemon(true);
                return t;
            });

    /**
     * 等应用完全启动后再开始消费：
     * 这时数据库连接、事务代理、Redis 连接都已就绪，不会出现“消费线程比容器先跑”的问题。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void init() {
        createConsumerGroupIfAbsent();
        SECKILL_ORDER_EXECUTOR.submit(new VoucherOrderHandler());
        log.info("秒杀订单消费者已启动");
    }

    /**
     * 创建消费组。如果 Redis 里还没有 stream.orders，mkStream=true 会顺便把 stream 建出来。
     * 组已存在时 Redis 返回 BUSYGROUP，属于正常情况，忽略即可。
     */
    private void createConsumerGroupIfAbsent() {
        try {
            // 底层命令带 mkStream=true：stream 不存在时自动创建
            stringRedisTemplate.execute((RedisCallback<String>) connection ->
                    connection.streamCommands().xGroupCreate(
                            QUEUE_NAME.getBytes(StandardCharsets.UTF_8),
                            GROUP_NAME,
                            ReadOffset.from("0"),
                            true));
            log.info("已创建消费组 {} / {}", QUEUE_NAME, GROUP_NAME);
        } catch (Exception e) {
            // BUSYGROUP：组已存在，属于正常情况
            log.debug("消费组已存在或创建失败：{}", e.getMessage());
        }
    }

    /**
     * 处理一条订单消息。
     *
     * @return true 表示可以 ack（成功，或属于无需重试的业务终态）；
     *         false 表示需要留在 pending-list 里稍后重试。
     */
    private boolean handleVoucherOrder(VoucherOrder voucherOrder) {
        Long userId = voucherOrder.getUserId();
        RLock lock = redissonClient.getLock("lock:order:" + userId);
        boolean locked = false;
        try {
            // waitTime=0：拿不到就立刻返回，避免消费线程被长时间阻塞
            locked = lock.tryLock(0, 30, TimeUnit.SECONDS);
            if (!locked) {
                log.warn("订单正在被处理，稍后重试, userId={}, orderId={}", userId, voucherOrder.getId());
                return false;
            }
            self.createVoucherOrder(voucherOrder);
            return true;
        } catch (InterruptedException e) {
            // 恢复中断标记，让外层循环知道要退出
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            log.error("处理订单失败, orderId={}", voucherOrder.getId(), e);
            return false;
        } finally {
            // 只释放自己持有的锁，防止误释放别人的锁
            if (locked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private VoucherOrder toVoucherOrder(MapRecord<String, Object, Object> record) {
        return BeanUtil.fillBeanWithMap(record.getValue(), new VoucherOrder(), true);
    }

    /**
     * 主消费循环：不断读取新消息。
     */
    private class VoucherOrderHandler implements Runnable {

        @Override
        public void run() {
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    List<MapRecord<String, Object, Object>> list = stringRedisTemplate.opsForStream().read(
                            Consumer.from(GROUP_NAME, CONSUMER_NAME),
                            StreamReadOptions.empty().count(10).block(Duration.ofSeconds(2)),
                            StreamOffset.create(QUEUE_NAME, ReadOffset.lastConsumed())
                    );
                    if (list == null || list.isEmpty()) {
                        continue;
                    }
                    for (MapRecord<String, Object, Object> record : list) {
                        VoucherOrder order = toVoucherOrder(record);
                        if (handleVoucherOrder(order)) {
                            // 处理成功才 ack；失败就留在 pending-list 里
                            stringRedisTemplate.opsForStream()
                                    .acknowledge(QUEUE_NAME, GROUP_NAME, record.getId());
                        }
                    }
                } catch (Exception e) {
                    log.error("读取订单消息异常，转去处理 pending-list", e);
                    handlePendingList();
                }
            }
        }
    }

    /**
     * 处理 pending-list（消费了但没 ack 的消息）。
     * 一次最多处理 10 条；遇到失败就退出本轮，交给主循环，避免死循环把 CPU 打满。
     */
    private void handlePendingList() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                List<MapRecord<String, Object, Object>> list = stringRedisTemplate.opsForStream().read(
                        Consumer.from(GROUP_NAME, CONSUMER_NAME),
                        StreamReadOptions.empty().count(10),
                        StreamOffset.create(QUEUE_NAME, ReadOffset.from("0"))
                );
                if (list == null || list.isEmpty()) {
                    return;
                }
                for (MapRecord<String, Object, Object> record : list) {
                    VoucherOrder order = toVoucherOrder(record);
                    if (handleVoucherOrder(order)) {
                        stringRedisTemplate.opsForStream()
                                .acknowledge(QUEUE_NAME, GROUP_NAME, record.getId());
                    } else {
                        // 失败：等一会儿再让主循环重试，避免忙等
                        Thread.sleep(500);
                        return;
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.error("处理 pending-list 异常", e);
                try {
                    Thread.sleep(500);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    /**
     * 秒杀优惠券：只做 Redis 预扣，真正的落库交给后台消费线程。
     */
    @Override
    public Result seckillVoucher(Long voucherId) {
        Long userId = UserHolder.getUser().getId();
        long orderId = redisIdWorker.nextId("order");

        Long result = stringRedisTemplate.execute(
                SECKILL_SCRIPT,
                Collections.emptyList(),
                voucherId.toString(),
                userId.toString(),
                String.valueOf(orderId)
        );
        // Lua 约定：0 成功，1 库存不足，2 重复下单
        int r = result == null ? -1 : result.intValue();
        if (r != 0) {
            return Result.fail(r == 1 ? "库存不足！" : "请勿重复下单！");
        }
        return Result.ok(orderId);
    }

    /**
     * 订单落库。通过 self 调用，@Transactional 才会生效。
     */
    @Override
    @Transactional
    public void createVoucherOrder(VoucherOrder voucherOrder) {
        Long userId = voucherOrder.getUserId();

        // 二次幂等校验：即使 MQ 重复投递，也不会生成两笔订单
        long count = query()
                .eq("user_id", userId)
                .eq("voucher_id", voucherOrder.getVoucherId())
                .count();
        if (count > 0) {
            log.info("用户已购买过该优惠券，跳过, userId={}, voucherId={}",
                    userId, voucherOrder.getVoucherId());
            return;
        }

        // 数据库库存扣减：带上 stock > 0 条件，防止超卖
        boolean success = seckillVoucherService.update()
                .setSql("stock = stock - 1")
                .eq("voucher_id", voucherOrder.getVoucherId())
                .gt("stock", 0)
                .update();
        if (!success) {
            // Redis 已扣减但数据库库存不足，属于数据不一致，记录日志留给对账处理
            log.error("数据库库存不足，需对账处理, voucherId={}, orderId={}",
                    voucherOrder.getVoucherId(), voucherOrder.getId());
            return;
        }

        save(voucherOrder);
    }

    /**
     * 应用关闭时，停掉消费线程。
     */
    @PreDestroy
    public void destroy() {
        SECKILL_ORDER_EXECUTOR.shutdownNow();
    }
}
