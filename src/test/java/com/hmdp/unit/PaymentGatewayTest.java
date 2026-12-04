package com.hmdp.unit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmdp.client.payment.MockPaymentGateway;
import com.hmdp.client.payment.PaymentGateway;
import com.hmdp.common.exception.BizException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 支付回调签名 / 验签 / 报文解析的单元测试。
 *
 * 这一层是钱相关的最外层防线：签名不对、金额被改过都必须拒绝。
 */
class PaymentGatewayTest {

    private static final String SECRET = "test-secret";

    private static final String BODY =
            "{\"payment_no\":\"PY202612040001\",\"provider_trade_no\":\"MOCK1\","
                    + "\"amount\":100,\"status\":\"SUCCESS\"}";

    private MockPaymentGateway gateway;

    @BeforeEach
    void setUp() {
        gateway = new MockPaymentGateway(new ObjectMapper(), SECRET);
    }

    @Test
    @DisplayName("同一份报文签名结果稳定")
    void signatureIsStable() {
        String first = gateway.sign(BODY);
        String second = gateway.sign(BODY);
        assertThat(first).isEqualTo(second).hasSize(64); // HMAC-SHA256 十六进制
    }

    @Test
    @DisplayName("正确签名验签通过")
    void verifyAcceptsValidSignature() {
        assertThat(gateway.verify(BODY, gateway.sign(BODY))).isTrue();
    }

    @Test
    @DisplayName("报文被篡改后验签失败")
    void verifyRejectsTamperedBody() {
        String signature = gateway.sign(BODY);
        String tampered = BODY.replace("\"amount\":100", "\"amount\":1");
        assertThat(gateway.verify(tampered, signature)).isFalse();
    }

    @Test
    @DisplayName("换一个密钥签名也对不上")
    void verifyRejectsWrongSecret() {
        MockPaymentGateway other = new MockPaymentGateway(new ObjectMapper(), "another-secret");
        assertThat(gateway.verify(BODY, other.sign(BODY))).isFalse();
    }

    @Test
    @DisplayName("空签名直接拒绝")
    void verifyRejectsBlankSignature() {
        assertThat(gateway.verify(BODY, null)).isFalse();
        assertThat(gateway.verify(BODY, "")).isFalse();
        assertThat(gateway.verify(BODY, "   ")).isFalse();
    }

    @Test
    @DisplayName("解析回调报文各字段")
    void parseCallbackBody() {
        PaymentGateway.CallbackPayload payload = gateway.parse(BODY);
        assertThat(payload.paymentNo()).isEqualTo("PY202612040001");
        assertThat(payload.providerTradeNo()).isEqualTo("MOCK1");
        assertThat(payload.amount()).isEqualTo(100L);
        assertThat(payload.status()).isEqualTo("SUCCESS");
    }

    @Test
    @DisplayName("非法 JSON 报 400")
    void parseRejectsBrokenJson() {
        assertThatThrownBy(() -> gateway.parse("{not-json"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("格式错误");
    }

    @Test
    @DisplayName("收银台地址带上支付单号")
    void prepayUrlCarriesPaymentNo() {
        assertThat(gateway.prepayUrl("PY1")).contains("payment_no=PY1");
        assertThat(gateway.channel()).isEqualTo("mock");
    }
}
