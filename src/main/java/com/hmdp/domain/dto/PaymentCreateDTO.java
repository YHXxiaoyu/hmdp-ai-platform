package com.hmdp.domain.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 创建支付单入参。
 *
 * 只传订单 id：金额由服务端从券里取，前端不能定价。
 */
@Data
public class PaymentCreateDTO {

    @NotNull(message = "orderId 不能为空")
    private Long orderId;
}