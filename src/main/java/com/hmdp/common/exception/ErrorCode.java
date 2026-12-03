package com.hmdp.common.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 业务错误码。
 *
 * 分段规则：
 *   200      成功
 *   400~599  通用请求错误
 *   1xxx     用户
 *   2xxx     店铺
 *   3xxx     交易（券 / 订单 / 支付）
 *   4xxx     AI
 */
@Getter
@AllArgsConstructor
public enum ErrorCode {

    OK(200, "ok"),

    BAD_REQUEST(400, "请求参数不合法"),
    UNAUTHORIZED(401, "请先登录"),
    FORBIDDEN(403, "无权访问"),
    NOT_FOUND(404, "资源不存在"),
    METHOD_NOT_ALLOWED(405, "请求方法不支持"),
    CONFLICT(409, "数据冲突"),
    INTERNAL_ERROR(500, "服务器异常"),

    USER_NOT_FOUND(1001, "用户不存在"),
    PHONE_INVALID(1002, "手机号格式不正确"),
    CODE_INVALID(1003, "验证码不正确或已过期"),
    USER_ALREADY_EXISTS(1004, "手机号已注册"),

    SHOP_NOT_FOUND(2001, "店铺不存在"),
    SHOP_CLOSED(2002, "店铺已停业"),

    VOUCHER_NOT_FOUND(3001, "优惠券不存在"),
    VOUCHER_SOLD_OUT(3002, "库存不足"),
    VOUCHER_ALREADY_BOUGHT(3003, "每人限购一张"),
    ORDER_NOT_FOUND(3004, "订单不存在"),
    ORDER_STATUS_INVALID(3005, "订单状态不允许该操作"),
    ORDER_NO_PERMISSION(3006, "无权查看该订单"),
    PAYMENT_NOT_FOUND(3007, "支付单不存在"),
    PAYMENT_SIGNATURE_INVALID(3008, "支付回调签名校验失败"),
    PAYMENT_AMOUNT_MISMATCH(3009, "回调金额与支付单不一致"),

    AI_SERVICE_UNAVAILABLE(4001, "AI 服务暂不可用");

    private final int code;
    private final String message;
}