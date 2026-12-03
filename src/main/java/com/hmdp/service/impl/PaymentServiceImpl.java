package com.hmdp.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmdp.common.context.UserHolder;
import com.hmdp.common.exception.BizException;
import com.hmdp.common.exception.ErrorCode;
import com.hmdp.domain.dto.UserDTO;
import com.hmdp.domain.po.Payment;
import com.hmdp.domain.po.Voucher;
import com.hmdp.domain.po.VoucherOrder;
import com.hmdp.domain.vo.PaymentVO;
import com.hmdp.mapper.PaymentMapper;
import com.hmdp.service.IPaymentService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.service.IVoucherService;
import com.hmdp.client.payment.PaymentGateway;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 支付单服务。
 *
 * 核心是 handleCallback：验签、金额核对、幂等、条件更新、推进订单，
 * 每一步都对应一个真实支付渠道会遇到的坑。
 */
@Slf4j
@Service
public class PaymentServiceImpl extends ServiceImpl<PaymentMapper, Payment>
        implements IPaymentService {

    /** 支付单号里的时间部分 */
    private static final DateTimeFormatter NUMBER_TIME =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    @Resource
    private IVoucherOrderService orderService;
    @Resource
    private IVoucherService voucherService;
    @Resource
    private PaymentGateway paymentGateway;
    @Resource
    private ObjectMapper objectMapper;

    @Override
    @Transactional
    public PaymentVO create(Long orderId) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }

        // 1. 订单归属、状态校验
        VoucherOrder order = orderService.getById(orderId);
        if (order == null) {
            throw new BizException(ErrorCode.ORDER_NOT_FOUND);
        }
        if (!order.getUserId().equals(user.getId())) {
            throw new BizException(ErrorCode.ORDER_NO_PERMISSION);
        }
        if (order.getStatus() == null || order.getStatus() != VoucherOrderServiceImpl.STATUS_UNPAID) {
            throw new BizException(ErrorCode.ORDER_STATUS_INVALID, "订单当前状态不能支付");
        }

        // 2. 已经有一张待支付单就复用，避免用户来回点创建出一堆
        Payment existing = query()
                .eq("order_id", orderId)
                .eq("status", Payment.STATUS_PENDING)
                .one();
        if (existing != null) {
            return toVO(existing);
        }

        // 3. 金额从券里取，前端传不了
        Voucher voucher = voucherService.getById(order.getVoucherId());
        if (voucher == null) {
            throw new BizException(ErrorCode.VOUCHER_NOT_FOUND);
        }

        Payment payment = new Payment()
                .setPaymentNo(paymentNo())
                .setOrderId(orderId)
                .setUserId(user.getId())
                .setAmount(voucher.getPayValue())
                .setChannel(paymentGateway.channel())
                .setStatus(Payment.STATUS_PENDING)
                .setCreateTime(LocalDateTime.now());
        save(payment);

        return toVO(getById(payment.getId()));
    }

    @Override
    @Transactional
    public PaymentVO mockPay(String paymentNo) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }

        // 只能支付自己的支付单
        Payment payment = query()
                .eq("payment_no", paymentNo)
                .eq("user_id", user.getId())
                .one();
        if (payment == null) {
            throw new BizException(ErrorCode.PAYMENT_NOT_FOUND);
        }
        if (Payment.STATUS_PAID.equals(payment.getStatus())) {
            return toVO(payment);
        }
        if (Payment.STATUS_CLOSED.equals(payment.getStatus())) {
            throw new BizException(ErrorCode.ORDER_STATUS_INVALID, "支付单已关闭，请重新下单");
        }

        // 模拟渠道侧支付成功：构造回调和签名，
        // 然后走与真实渠道回调完全相同的处理逻辑
        String providerTradeNo = "MOCK" + payment.getPaymentNo();
        String rawBody = callbackBody(payment, providerTradeNo);
        String signature = paymentGateway.sign(rawBody);
        handleCallback(rawBody, signature);

        return toVO(getById(payment.getId()));
    }

    /**
     * 渠道回调处理。
     *
     * 真实渠道会重试回调，所以「重复到达不产生副作用」是必须的；
     * 两个回调同时到达时，靠条件更新保证只有一个能推进。
     */
    @Override
    @Transactional
    public void handleCallback(String rawBody, String signature) {
        // 1. 先验签。没有签名或签名不对，一律不处理
        if (!paymentGateway.verify(rawBody, signature)) {
            throw new BizException(ErrorCode.PAYMENT_SIGNATURE_INVALID);
        }

        PaymentGateway.CallbackPayload payload = paymentGateway.parse(rawBody);
        if (!"SUCCESS".equalsIgnoreCase(payload.status())) {
            log.info("支付回调非成功状态，忽略: {}", payload.status());
            return;
        }

        // 2. 回调没有登录态，只能按支付单号定位
        Payment payment = query()
                .eq("payment_no", payload.paymentNo())
                .one();
        if (payment == null) {
            throw new BizException(ErrorCode.PAYMENT_NOT_FOUND);
        }
        if (payment.getAmount() == null || payload.amount() == null
                || !payment.getAmount().equals(payload.amount())) {
            throw new BizException(ErrorCode.PAYMENT_AMOUNT_MISMATCH);
        }

        // 3. 幂等：已经处理过就直接返回
        if (Payment.STATUS_PAID.equals(payment.getStatus())) {
            return;
        }
        if (Payment.STATUS_CLOSED.equals(payment.getStatus())) {
            log.warn("支付单已关闭，忽略回调: {}", payload.paymentNo());
            return;
        }

        // 4. 条件更新：只有 pending → paid 才算抢到处理权
        boolean updated = update()
                .set("status", Payment.STATUS_PAID)
                .set("provider_trade_no", payload.providerTradeNo())
                .set("pay_time", LocalDateTime.now())
                .eq("id", payment.getId())
                .eq("status", Payment.STATUS_PENDING)
                .update();
        if (!updated) {
            Payment latest = getById(payment.getId());
            if (latest != null && Payment.STATUS_PAID.equals(latest.getStatus())) {
                return;
            }
            log.warn("支付单状态已被其它请求修改，忽略回调: {}", payload.paymentNo());
            return;
        }

        // 5. 推进订单：和支付单更新在同一个事务里。
        //    如果订单刚好被超时任务取消，markPaid 返回 false——
        //    钱已经收到了，这里不回滚支付单，只记日志交给对账/退款流程。
        boolean paid = orderService.markPaid(payment.getOrderId(), payment.getPaymentNo());
        if (!paid) {
            log.warn("支付成功但订单已不是待支付状态，需退款核对: orderId={}, paymentNo={}",
                    payment.getOrderId(), payment.getPaymentNo());
        }
    }

    private PaymentVO toVO(Payment payment) {
        return PaymentVO.from(payment, paymentGateway.prepayUrl(payment.getPaymentNo()));
    }

    /** 支付单号：PY + 时间 + 随机 6 位，数据库唯一索引兜底 */
    private String paymentNo() {
        String tail = UUID.randomUUID().toString()
                .replace("-", "")
                .substring(0, 6)
                .toUpperCase(Locale.ROOT);
        return "PY" + NUMBER_TIME.format(LocalDateTime.now()) + tail;
    }

    /** 构造 mock 渠道的回调报文；真实渠道里这段由渠道方生成 */
    private String callbackBody(Payment payment, String providerTradeNo) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("payment_no", payment.getPaymentNo());
        body.put("provider_trade_no", providerTradeNo);
        body.put("amount", payment.getAmount());
        body.put("status", "SUCCESS");
        body.put("paid_at", LocalDateTime.now().toString());
        try {
            return objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("构造支付回调报文失败", e);
        }
    }
}