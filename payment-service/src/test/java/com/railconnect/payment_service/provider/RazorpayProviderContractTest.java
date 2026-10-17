package com.railconnect.payment_service.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.payment_service.config.PaymentProviderProperties;
import com.railconnect.payment_service.domain.PaymentMethodType;
import com.railconnect.payment_service.domain.PaymentProviderType;
import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.RefundStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class RazorpayProviderContractTest {

    @Mock
    private ProviderLogService providerLogService;

    private RazorpayPaymentProvider provider;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        PaymentProviderProperties properties = new PaymentProviderProperties();
        properties.getRazorpay().setKeyId("rzp_test_mock");
        properties.getRazorpay().setKeySecret("rzp_secret_mock");
        properties.getRazorpay().setWebhookSecret("webhook_secret_mock");

        provider = new RazorpayPaymentProvider(properties, providerLogService, objectMapper);
    }

    @Test
    @DisplayName("Declares correct Razorpay capabilities")
    void declaresCapabilities() {
        ProviderCapabilities caps = provider.getCapabilities();

        assertThat(caps.getProviderType()).isEqualTo(PaymentProviderType.RAZORPAY);
        assertThat(caps.supportsMethod(PaymentMethodType.UPI)).isTrue();
        assertThat(caps.supportsMethod(PaymentMethodType.CARD)).isTrue();
        assertThat(caps.supportsMethod(PaymentMethodType.NET_BANKING)).isTrue();
        assertThat(caps.supportsMethod(PaymentMethodType.WALLET)).isTrue();
        assertThat(caps.supportsCurrency("INR")).isTrue();
        assertThat(caps.isSupportsPartialRefund()).isTrue();
        assertThat(caps.isSupportsInstantRefund()).isTrue();
        assertThat(caps.isSupportsCapture()).isTrue();
    }

    @Test
    @DisplayName("Parses payment.captured webhook correctly into NormalizedWebhookEvent")
    void parsesPaymentCapturedWebhook() {
        String payloadJson = """
                {
                    "event": "payment.captured",
                    "account_id": "acc_123",
                    "created_at": 1690000000,
                    "payload": {
                        "payment": {
                            "entity": {
                                "id": "pay_captured123",
                                "amount": 150000,
                                "currency": "INR",
                                "status": "captured"
                            }
                        }
                    }
                }
                """;

        NormalizedWebhookEvent event = provider.parseWebhookEvent(payloadJson.getBytes(), Map.of());

        assertThat(event.getEventType()).isEqualTo("payment.captured");
        assertThat(event.getProviderTransactionId()).isEqualTo("pay_captured123");
        assertThat(event.getPaymentStatus()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(event.getAmount()).isEqualByComparingTo(new BigDecimal("1500.00"));
        assertThat(event.getCurrency()).isEqualTo("INR");
    }

    @Test
    @DisplayName("Parses refund.processed webhook correctly into NormalizedWebhookEvent")
    void parsesRefundProcessedWebhook() {
        String payloadJson = """
                {
                    "event": "refund.processed",
                    "account_id": "acc_123",
                    "created_at": 1690000000,
                    "payload": {
                        "refund": {
                            "entity": {
                                "id": "rfnd_test999",
                                "payment_id": "pay_captured123",
                                "amount": 50000,
                                "currency": "INR",
                                "status": "processed"
                            }
                        }
                    }
                }
                """;

        NormalizedWebhookEvent event = provider.parseWebhookEvent(payloadJson.getBytes(), Map.of());

        assertThat(event.getEventType()).isEqualTo("refund.processed");
        assertThat(event.getProviderRefundId()).isEqualTo("rfnd_test999");
        assertThat(event.getProviderTransactionId()).isEqualTo("pay_captured123");
        assertThat(event.getRefundStatus()).isEqualTo(RefundStatus.REFUND_COMPLETED);
        assertThat(event.getAmount()).isEqualByComparingTo(new BigDecimal("500.00"));
    }
}
