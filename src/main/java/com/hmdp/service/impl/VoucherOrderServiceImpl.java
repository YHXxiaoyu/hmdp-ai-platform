package com.hmdp.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.common.Result;
import com.hmdp.common.constant.RedisConstants;
import com.hmdp.common.context.UserHolder;
import com.hmdp.common.exception.BizException;
import com.hmdp.common.exception.ErrorCode;
import com.hmdp.config.TraceIdFilter;
import com.hmdp.domain.dto.UserDTO;
import com.hmdp.domain.dto.mq.SeckillOrderMessage;
import com.hmdp.domain.po.Notice;
import com.hmdp.domain.po.Payment;
import com.hmdp.domain.po.Shop;
import com.hmdp.domain.po.Voucher;
import com.hmdp.domain.po.VoucherOrder;
import com.hmdp.mapper.PaymentMapper;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.INoticeService;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IShopService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.service.IVoucherService;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 秒杀订单服务。
 *
 * 下单链路：
 * 1. Lua 原子完成「库存校验 + 限购校验 + 扣减 + 写发件箱」
 * 2. OrderOutboxRelay 把发件箱里的消息转发到 RabbitMQ（失败重试，不丢）
 * 3. OrderCreateListener 消费落库（message_id 唯一索引保证幂等）
 * 4. 15 分钟后 OrderTimeoutListener 检查，未支付则取消并回补库存
 *
 * 支付链路（Phase 6）：
 * PaymentService 创建支付单 → 渠道回调验签 → markPaid() 把订单 1→2
 *
 * 核销链路（Phase 6）：
 * 商家在「待核销」列表里确认订单 → redeem() 把订单 2→3
 *
 * 退款链路（Phase 6）：
 * 用户申请 2→5 → 商家同意 5→6（回补库存）或拒绝 5→2
 */
@Service
@Slf4j
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder>
        implements IVoucherOrderService {

    /** 订单状态：1 未支付，2 已支付，3 已核销，4 已取消，5 退款中，6 已退款 */
    public static final int STATUS_UNPAID = 1;
    public static final int STATUS_PAID = 2;
    public static final int STATUS_USED = 3;
    public static final int STATUS_CANCELLED = 4;
    public static final int STATUS_REFUNDING = 5;
    public static final int STATUS_REFUNDED = 6;

    @Resource
    private ISeckillVoucherService seckillVoucherService;
    @Resource
    private IVoucherService voucherService;
    @Resource
    private IShopService shopService;
    @Resource
    private RedisIdWorker redisIdWorker;
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private PaymentMapper paymentMapper;
    @Resource
    private INoticeService noticeService;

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

        // 到这里「扣库存 + 写发件箱」已经原子完成，投递由 relay 负责。
        // 雪花 id 超过 JS 安全整数，必须转成字符串返回，否则前端会拿错订单号。
        return Result.ok(String.valueOf(orderId));
    }

    @Override
    @Transactional
    public boolean createOrder(SeckillOrderMessage msg) {
        // 第二道幂等：同一用户对同一张券只能有一笔有效订单（已取消/已退款的不算）
        long exists = query()
                .eq("user_id", msg.getUserId())
                .eq("voucher_id", msg.getVoucherId())
                .notIn("status", STATUS_CANCELLED, STATUS_REFUNDED)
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

        // 关闭这单还没支付的支付单：
        // 订单已经取消了，再来回调也不能把钱收进来
        paymentMapper.update(null, Wrappers.<Payment>lambdaUpdate()
                .set(Payment::getStatus, Payment.STATUS_CLOSED)
                .eq(Payment::getOrderId, orderId)
                .eq(Payment::getStatus, Payment.STATUS_PENDING));

        noticeService.notify(
                order.getUserId(),
                Notice.TYPE_ORDER,
                "订单已取消",
                "订单 " + orderId + " 超时未支付，已自动取消，库存已退回。",
                "order", orderId, null);

        log.info("订单超时已取消并回补库存: orderId={}, voucherId={}",
                orderId, order.getVoucherId());
        return true;
    }

    @Override
    @Transactional
    public boolean markPaid(Long orderId, String paymentNo) {
        // 条件更新：只有仍是「未支付」才允许推进，
        // 防止和超时取消并发时把已取消的订单改成已支付
        boolean updated = update()
                .set("status", STATUS_PAID)
                .set("pay_time", LocalDateTime.now())
                .eq("id", orderId)
                .eq("status", STATUS_UNPAID)
                .update();
        if (!updated) {
            log.warn("订单已不是待支付状态，放弃推进: orderId={}, paymentNo={}",
                    orderId, paymentNo);
            return false;
        }

        VoucherOrder order = getById(orderId);
        noticeService.notify(
                order.getUserId(),
                Notice.TYPE_ORDER,
                "支付成功",
                "订单 " + orderId + " 已支付成功，支付单号 " + paymentNo
                        + "，请在有效期内到店核销。",
                "order", orderId, null);

        return true;
    }

    @Override
    public Result myOrders(Integer current) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }

        Page<VoucherOrder> page = query()
                .eq("user_id", user.getId())
                .orderByDesc("create_time")
                .page(new Page<>(current == null ? 1 : current, 10));
        fillVoucherTitles(page.getRecords());
        return Result.ok(page.getRecords(), page.getTotal());
    }

    @Override
    public Result shopOrders(Long shopId, Integer status, Integer current) {
        // 用子查询限定本店：shopId 是 Long，不存在注入风险；
        // 比先查券 id 列表再 in(...) 少一次往返
        Page<VoucherOrder> page = query()
                .inSql("voucher_id", "SELECT id FROM tb_voucher WHERE shop_id = " + shopId)
                .eq(status != null, "status", status)
                .orderByDesc("create_time")
                .page(new Page<>(current == null ? 1 : current, 20));
        fillVoucherTitles(page.getRecords());
        return Result.ok(page.getRecords(), page.getTotal());
    }

    @Override
    @Transactional
    public Result redeem(Long shopId, Long orderId) {
        VoucherOrder order = getById(orderId);
        if (order == null) {
            throw new BizException(ErrorCode.ORDER_NOT_FOUND);
        }

        // 订单属于哪家店，要看它买的券；不是本店的单不能核销
        Voucher voucher = requireShopVoucher(shopId, order);

        if (order.getStatus() != null && order.getStatus() == STATUS_USED) {
            return Result.fail(ErrorCode.ORDER_STATUS_INVALID.getCode(), "该订单已核销");
        }

        // 条件更新：只有已支付的订单才能核销。
        // 两个店员同时扫码时，只有一个能改成功，不会重复核销
        boolean updated = update()
                .set("status", STATUS_USED)
                .set("use_time", LocalDateTime.now())
                .eq("id", orderId)
                .eq("status", STATUS_PAID)
                .update();
        if (!updated) {
            throw new BizException(ErrorCode.ORDER_STATUS_INVALID, "订单未支付或已核销");
        }

        noticeService.notify(
                order.getUserId(),
                Notice.TYPE_ORDER,
                "券已核销",
                "订单 " + orderId + " 的「" + voucher.getTitle()
                        + "」已核销，欢迎到店体验并发布评价。",
                "order", orderId, shopId);

        return Result.ok();
    }

    @Override
    @Transactional
    public Result applyRefund(Long orderId) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }

        VoucherOrder order = getById(orderId);
        if (order == null) {
            throw new BizException(ErrorCode.ORDER_NOT_FOUND);
        }
        if (!order.getUserId().equals(user.getId())) {
            throw new BizException(ErrorCode.ORDER_NO_PERMISSION);
        }

        // 先给用户一个明确提示，真正的并发拦截靠下面条件更新
        if (order.getStatus() != null && order.getStatus() == STATUS_REFUNDING) {
            return Result.fail(ErrorCode.ORDER_STATUS_INVALID.getCode(), "退款申请已提交，请等待商家处理");
        }
        if (order.getStatus() != null && order.getStatus() == STATUS_REFUNDED) {
            return Result.fail(ErrorCode.ORDER_STATUS_INVALID.getCode(), "订单已退款");
        }

        // 2→5：只有「已支付且未核销」的订单能申请退款。
        // 已核销(3)、未支付(1)、已取消(4) 都会更新 0 行
        boolean updated = update()
                .set("status", STATUS_REFUNDING)
                .eq("id", orderId)
                .eq("user_id", user.getId())
                .eq("status", STATUS_PAID)
                .update();
        if (!updated) {
            throw new BizException(ErrorCode.ORDER_STATUS_INVALID, "只有已支付且未核销的订单可以退款");
        }

        Voucher voucher = voucherService.getById(order.getVoucherId());
        Long shopId = voucher == null ? null : voucher.getShopId();
        String title = voucher == null ? "订单" : "「" + voucher.getTitle() + "」";

        // 告诉用户申请已提交
        noticeService.notify(
                order.getUserId(),
                Notice.TYPE_ORDER,
                "退款申请已提交",
                "订单 " + orderId + " " + title + " 的退款申请已提交，等待商家处理。",
                "order", orderId, shopId);

        // 告诉店主有退款要处理；店铺没有 owner_id 时 notify 内部会跳过
        if (shopId != null) {
            Shop shop = shopService.getById(shopId);
            if (shop != null) {
                noticeService.notify(
                        shop.getOwnerId(),
                        Notice.TYPE_ORDER,
                        "有新的退款申请",
                        "用户申请退款：订单 " + orderId + " " + title + "，请及时处理。",
                        "order", orderId, shopId);
            }
        }

        return Result.ok();
    }

    @Override
    @Transactional
    public Result approveRefund(Long shopId, Long orderId) {
        VoucherOrder order = getById(orderId);
        if (order == null) {
            throw new BizException(ErrorCode.ORDER_NOT_FOUND);
        }
        Voucher voucher = requireShopVoucher(shopId, order);

        // 5→6：只有退款中的订单能同意，防止重复处理
        boolean updated = update()
                .set("status", STATUS_REFUNDED)
                .set("refund_time", LocalDateTime.now())
                .eq("id", orderId)
                .eq("status", STATUS_REFUNDING)
                .update();
        if (!updated) {
            throw new BizException(ErrorCode.ORDER_STATUS_INVALID, "订单不在退款中");
        }

        // 库存回补：DB 必回补；Redis 只在库存 key 还在时回补，
        // 否则会给一张已经结束的券凭空造出一个库存 key
        seckillVoucherService.update()
                .setSql("stock = stock + 1")
                .eq("voucher_id", order.getVoucherId())
                .update();

        String stockKey = RedisConstants.SECKILL_STOCK_KEY + order.getVoucherId();
        if (Boolean.TRUE.equals(stringRedisTemplate.hasKey(stockKey))) {
            stringRedisTemplate.opsForValue().increment(stockKey);
        }
        // 退款后允许用户重新购买同一张券
        stringRedisTemplate.opsForSet()
                .remove(RedisConstants.SECKILL_ORDER_KEY + order.getVoucherId(),
                        order.getUserId().toString());

        // 支付单同步标记已退款；真实渠道这里还要调退款接口
        paymentMapper.update(null, Wrappers.<Payment>lambdaUpdate()
                .set(Payment::getStatus, Payment.STATUS_REFUNDED)
                .eq(Payment::getOrderId, orderId)
                .eq(Payment::getStatus, Payment.STATUS_PAID));

        noticeService.notify(
                order.getUserId(),
                Notice.TYPE_ORDER,
                "退款成功",
                "订单 " + orderId + " 的「" + voucher.getTitle()
                        + "」退款已处理，款项将原路退回。",
                "order", orderId, shopId);

        log.info("退款完成: orderId={}, voucherId={}", orderId, order.getVoucherId());
        return Result.ok();
    }

    @Override
    @Transactional
    public Result rejectRefund(Long shopId, Long orderId) {
        VoucherOrder order = getById(orderId);
        if (order == null) {
            throw new BizException(ErrorCode.ORDER_NOT_FOUND);
        }
        Voucher voucher = requireShopVoucher(shopId, order);

        // 5→2：拒绝后订单恢复成已支付，用户仍然可以到店使用
        boolean updated = update()
                .set("status", STATUS_PAID)
                .eq("id", orderId)
                .eq("status", STATUS_REFUNDING)
                .update();
        if (!updated) {
            throw new BizException(ErrorCode.ORDER_STATUS_INVALID, "订单不在退款中");
        }

        noticeService.notify(
                order.getUserId(),
                Notice.TYPE_ORDER,
                "退款申请未通过",
                "订单 " + orderId + " 的「" + voucher.getTitle()
                        + "」退款申请未通过，订单仍可正常使用。",
                "order", orderId, shopId);

        return Result.ok();
    }

    /** 校验订单买的券属于这家店，并返回券 */
    private Voucher requireShopVoucher(Long shopId, VoucherOrder order) {
        Voucher voucher = voucherService.getById(order.getVoucherId());
        if (voucher == null || !shopId.equals(voucher.getShopId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "该订单不属于你的店");
        }
        return voucher;
    }

    /** 批量补券标题，避免列表里每条都查一次库 */
    private void fillVoucherTitles(List<VoucherOrder> orders) {
        if (orders == null || orders.isEmpty()) {
            return;
        }
        List<Long> voucherIds = orders.stream()
                .map(VoucherOrder::getVoucherId)
                .distinct()
                .toList();
        Map<Long, String> titleMap = voucherService.listByIds(voucherIds).stream()
                .collect(Collectors.toMap(
                        Voucher::getId,
                        v -> v.getTitle() == null ? "" : v.getTitle(),
                        (a, b) -> a));
        for (VoucherOrder order : orders) {
            order.setVoucherTitle(titleMap.get(order.getVoucherId()));
        }
    }
}