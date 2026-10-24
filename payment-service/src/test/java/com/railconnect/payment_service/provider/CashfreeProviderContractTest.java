package com.railconnect.payment_service.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.payment_service.config.PaymentProviderProperties;
import com.railconnect.payment_service.domain.PaymentMethodType;
import com.railconnect.payment_service.domain.PaymentProviderType;
import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.RefundStatus;
import com.railconnect.payment_service.exception.ProviderRequestFailedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class CashfreeProviderContractTest {

    @Mock
    private ProviderLogService providerLogService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private PaymentProviderProperties properties;
    private CashfreePaymentProvider provider;

    private static final String TEST_SECRET = "cf_test_secret_key_1234567890";
    private static final String TEST_APP_ID = "cf_test_app_id_123456";

    @BeforeEach
    void setUp() {
        properties = new PaymentProviderProperties();
        properties.getCashfree().setAppId(TEST_APP_ID);
        properties.getCashfree().setSecretKey(TEST_SECRET);
        properties.getCashfree().setEnvironment("SANDBOX");

        provider = new CashfreePaymentProvider(properties, providerLogService, objectMapper);
    }

    @Test
    @DisplayName("Declares correct Cashfree capabilities")
    void capabilitiesMatch() {
        ProviderCapabilities caps = provider.getCapabilities();

        assertThat(caps.getProviderType()).isEqualTo(PaymentProviderType.CASHFREE);
        assertThat(caps.supportsCurrency("INR")).isTrue();
        assertThat(caps.supportsCurrency("USD")).isFalse();
        assertThat(caps.supportsCurrency("EUR")).isFalse();
        assertThat(caps.supportsMethod(PaymentMethodType.CARD)).isTrue();
        assertThat(caps.supportsMethod(PaymentMethodType.UPI)).isTrue();
        assertThat(caps.supportsMethod(PaymentMethodType.NETBANKING)).isTrue();
        assertThat(caps.supportsMethod(PaymentMethodType.WALLET)).isTrue();
        assertThat(caps.isSupportsPartialRefund()).isTrue();
        assertThat(caps.isSupportsInstantRefund()).isTrue();
        assertThat(caps.isSupportsCapture()).isTrue();
    }

    @Test
    @DisplayName("Rejects non-INR currency during payment initiation")
    void rejectsNonInrCurrency() {
        NormalizedPaymentRequest request = new NormalizedPaymentRequest(
                "tx_123", "booking_123", "pnr_123",
                BigDecimal.valueOf(100.00), "USD",
                PaymentMethodType.CARD, "idem_123"
        );

        // A domain exception is raised rather than a raw IllegalArgumentException, so the global
        // handler can map it to a proper 4xx provider error instead of a 500.
        assertThatThrownBy(() -> provider.initiatePayment(request))
                .isInstanceOf(ProviderRequestFailedException.class)
                .hasMessageContaining("INR only");
    }

    @Test
    @DisplayName("Validates webhook signature with exact raw body, timestamp, and correct secret")
    void verifiesValidWebhookSignature() throws Exception {
        String rawBody = "{\"type\":\"PAYMENT_SUCCESS_WEBHOOK\",\"data\":{\"order\":{\"order_id\":\"tx_1\"}}}";
        String timestamp = "1726315200";

        String signature = computeCashfreeSignature(rawBody, timestamp, TEST_SECRET);

        Map<String, String> headers = Map.of(
                "x-webhook-signature", signature,
                "x-webhook-timestamp", timestamp
        );

        boolean isValid = provider.verifyWebhookSignature(rawBody.getBytes(StandardCharsets.UTF_8), headers);
        assertThat(isValid).isTrue();
    }

    @Test
    @DisplayName("Fails signature verification if raw payload is modified")
    void failsOnModifiedPayload() throws Exception {
        String rawBody = "{\"type\":\"PAYMENT_SUCCESS_WEBHOOK\",\"data\":{\"order\":{\"order_id\":\"tx_1\"}}}";
        String timestamp = "1726315200";

        String signature = computeCashfreeSignature(rawBody, timestamp, TEST_SECRET);

        String tamperedBody = "{\"type\":\"PAYMENT_SUCCESS_WEBHOOK\",\"data\":{\"order\":{\"order_id\":\"tx_TAMPERED\"}}}";

        Map<String, String> headers = Map.of(
                "x-webhook-signature", signature,
                "x-webhook-timestamp", timestamp
        );

        boolean isValid = provider.verifyWebhookSignature(tamperedBody.getBytes(StandardCharsets.UTF_8), headers);
        assertThat(isValid).isFalse();
    }

    @Test
    @DisplayName("Fails signature verification if timestamp is modified")
    void failsOnModifiedTimestamp() throws Exception {
        String rawBody = "{\"type\":\"PAYMENT_SUCCESS_WEBHOOK\",\"data\":{\"order\":{\"order_id\":\"tx_1\"}}}";
        String timestamp = "1726315200";

        String signature = computeCashfreeSignature(rawBody, timestamp, TEST_SECRET);

        Map<String, String> headers = Map.of(
                "x-webhook-signature", signature,
                "x-webhook-timestamp", "1726319999" // altered timestamp
        );

        boolean isValid = provider.verifyWebhookSignature(rawBody.getBytes(StandardCharsets.UTF_8), headers);
        assertThat(isValid).isFalse();
    }

    @Test
    @DisplayName("Fails signature verification if signed with wrong secret")
    void failsOnWrongSecret() throws Exception {
        String rawBody = "{\"type\":\"PAYMENT_SUCCESS_WEBHOOK\",\"data\":{\"order\":{\"order_id\":\"tx_1\"}}}";
        String timestamp = "1726315200";

        String signature = computeCashfreeSignature(rawBody, timestamp, "wrong_secret_key");

        Map<String, String> headers = Map.of(
                "x-webhook-signature", signature,
                "x-webhook-timestamp", timestamp
        );

        boolean isValid = provider.verifyWebhookSignature(rawBody.getBytes(StandardCharsets.UTF_8), headers);
        assertThat(isValid).isFalse();
    }

    @Test
    @DisplayName("Fails signature verification when headers are missing")
    void failsOnMissingHeaders() {
        byte[] payload = "{}".getBytes(StandardCharsets.UTF_8);
        assertThat(provider.verifyWebhookSignature(payload, Map.of())).isFalse();
        assertThat(provider.verifyWebhookSignature(payload, null)).isFalse();
        assertThat(provider.verifyWebhookSignature(payload, Map.of("x-webhook-signature", "sig"))).isFalse();
    }

    @Test
    @DisplayName("Parses PAYMENT_SUCCESS_WEBHOOK into NormalizedWebhookEvent")
    void parsesPaymentSuccessWebhook() {
        String json = """
                {
                  "type": "PAYMENT_SUCCESS_WEBHOOK",
                  "event_time": "2026-09-14T17:00:00+05:30",
                  "data": {
                    "order": {
                      "order_id": "tx_order_101",
                      "order_amount": 1500.00,
                      "order_currency": "INR"
                    },
                    "payment": {
                      "cf_payment_id": "1453002795",
                      "payment_status": "SUCCESS",
                      "payment_amount": 1500.00,
                      "payment_currency": "INR"
                    }
                  }
                }
                """;

        NormalizedWebhookEvent event = provider.parseWebhookEvent(json.getBytes(StandardCharsets.UTF_8), Map.of());

        assertThat(event.getEventType()).isEqualTo("PAYMENT_SUCCESS_WEBHOOK");
        assertThat(event.getProviderTransactionId()).isEqualTo("tx_order_101");
        // Dedupe key is "EVENT:entity" so the boundary is unambiguous for numeric provider ids.
        assertThat(event.getProviderEventId()).isEqualTo("PAYMENT_SUCCESS_WEBHOOK:1453002795");
        assertThat(event.getAmount()).isEqualByComparingTo(new BigDecimal("1500.00"));
        assertThat(event.getCurrency()).isEqualTo("INR");
        assertThat(event.getPaymentStatus()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(event.getRefundStatus()).isNull();
    }

    @Test
    @DisplayName("Parses PAYMENT_FAILED_WEBHOOK into NormalizedWebhookEvent")
    void parsesPaymentFailedWebhook() {
        String json = """
                {
                  "type": "PAYMENT_FAILED_WEBHOOK",
                  "event_time": "2026-09-14T17:00:00+05:30",
                  "data": {
                    "order": {
                      "order_id": "tx_order_102",
                      "order_amount": 750.00,
                      "order_currency": "INR"
                    },
                    "payment": {
                      "cf_payment_id": "1453002796",
                      "payment_status": "FAILED",
                      "payment_amount": 750.00,
                      "payment_currency": "INR"
                    }
                  }
                }
                """;

        NormalizedWebhookEvent event = provider.parseWebhookEvent(json.getBytes(StandardCharsets.UTF_8), Map.of());

        assertThat(event.getEventType()).isEqualTo("PAYMENT_FAILED_WEBHOOK");
        assertThat(event.getProviderTransactionId()).isEqualTo("tx_order_102");
        assertThat(event.getPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    @DisplayName("Parses REFUND_STATUS_WEBHOOK into NormalizedWebhookEvent")
    void parsesRefundStatusWebhook() {
        String json = """
                {
                  "type": "REFUND_STATUS_WEBHOOK",
                  "event_time": "2026-09-14T17:05:00+05:30",
                  "data": {
                    "refund": {
                      "cf_refund_id": 998877,
                      "refund_id": "ref_client_1",
                      "order_id": "tx_order_101",
                      "refund_amount": 500.00,
                      "refund_currency": "INR",
                      "refund_status": "SUCCESS"
                    }
                  }
                }
                """;

        NormalizedWebhookEvent event = provider.parseWebhookEvent(json.getBytes(StandardCharsets.UTF_8), Map.of());

        assertThat(event.getEventType()).isEqualTo("REFUND_STATUS_WEBHOOK");
        assertThat(event.getProviderTransactionId()).isEqualTo("tx_order_101");
        assertThat(event.getProviderRefundId()).isEqualTo("998877");
        assertThat(event.getProviderEventId()).isEqualTo("REFUND_STATUS_WEBHOOK:998877");
        assertThat(event.getAmount()).isEqualByComparingTo(new BigDecimal("500.00"));
        assertThat(event.getRefundStatus()).isEqualTo(RefundStatus.REFUND_COMPLETED);
    }

    private String computeCashfreeSignature(String rawBody, String timestamp, String secret) throws Exception {
        String dataToSign = timestamp + rawBody;
        Mac sha256HMAC = Mac.getInstance("HmacSHA256");
        SecretKeySpec secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        sha256HMAC.init(secretKey);
        byte[] hmacBytes = sha256HMAC.doFinal(dataToSign.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(hmacBytes);
    }
}
