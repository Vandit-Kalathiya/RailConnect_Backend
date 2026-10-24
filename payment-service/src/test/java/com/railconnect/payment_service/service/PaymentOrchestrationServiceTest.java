package com.railconnect.payment_service.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.payment_service.config.PaymentProviderProperties;
import com.railconnect.payment_service.domain.PaymentMethodType;
import com.railconnect.payment_service.domain.PaymentProviderType;
import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.dto.InitiatePaymentRequest;
import com.railconnect.payment_service.dto.InitiatePaymentResponse;
import com.railconnect.payment_service.dto.PaymentDto;
import com.railconnect.payment_service.dto.VerifyPaymentRequest;
import com.railconnect.payment_service.entity.PaymentTransaction;
import com.railconnect.payment_service.exception.IdempotencyKeyRequiredException;
import com.railconnect.payment_service.provider.*;
import com.railconnect.payment_service.repository.PaymentTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentOrchestrationServiceTest {

    @Mock
    private PaymentTransactionRepository transactionRepository;

    @Mock
    private PaymentProviderRegistry providerRegistry;

    @Mock
    private IdempotencyService idempotencyService;

    @Mock
    private PaymentOutboxService outboxService;

    @Mock
    private PaymentProvider razorpayProvider;

    private PaymentOrchestrationService orchestrationService;

    @BeforeEach
    void setUp() {
        orchestrationService = new PaymentOrchestrationService(
                transactionRepository,
                providerRegistry,
                idempotencyService,
                outboxService
        );
    }

    @Test
    @DisplayName("Initiating payment requires an idempotency key")
    void requiresIdempotencyKey() {
        InitiatePaymentRequest request = new InitiatePaymentRequest("b-1", "1234567890", new BigDecimal("500.00"), "INR", "RAZORPAY", null);

        assertThatThrownBy(() -> orchestrationService.initiatePayment(request, null, "u-1"))
                .isInstanceOf(IdempotencyKeyRequiredException.class);
    }

    @Test
    @DisplayName("Initiates payment successfully, saves transaction, and enqueues outbox event")
    void initiatePaymentSuccess() {
        InitiatePaymentRequest request = new InitiatePaymentRequest("b-1", "1234567890", new BigDecimal("500.00"), "INR", "RAZORPAY", "idem-1");

        when(idempotencyService.acquireOrReplay(eq("idem-1"), any()))
                .thenReturn(new IdempotencyService.AcquireResult(IdempotencyService.AcquireStatus.NEW, null));

        when(providerRegistry.getProvider("RAZORPAY")).thenReturn(razorpayProvider);
        when(razorpayProvider.getProviderType()).thenReturn(PaymentProviderType.RAZORPAY);
        when(razorpayProvider.getCapabilities()).thenReturn(new ProviderCapabilities(
                PaymentProviderType.RAZORPAY,
                Set.of(PaymentMethodType.CARD, PaymentMethodType.UPI),
                Set.of("INR"),
                true, true, true
        ));

        NormalizedPaymentResult providerResult = new NormalizedPaymentResult(
                "order_12345",
                "token_xyz",
                PaymentStatus.PENDING,
                Map.of("id", "order_12345")
        );
        when(razorpayProvider.initiatePayment(any())).thenReturn(providerResult);

        InitiatePaymentResponse response = orchestrationService.initiatePayment(request, "idem-1", "u-1");

        assertThat(response).isNotNull();
        assertThat(response.getGatewayOrderId()).isEqualTo("order_12345");
        assertThat(response.getStatus()).isEqualTo("PENDING");

        // Verify transaction saved
        ArgumentCaptor<PaymentTransaction> txCaptor = ArgumentCaptor.forClass(PaymentTransaction.class);
        verify(transactionRepository, atLeastOnce()).save(txCaptor.capture());
        PaymentTransaction savedTx = txCaptor.getValue();
        assertThat(savedTx.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(savedTx.getProviderTransactionId()).isEqualTo("order_12345");

        // Verify outbox event enqueued
        verify(outboxService).enqueueEvent(eq("PaymentTransaction"), any(), eq("PaymentInitiated"), any());

        // Verify idempotency completion
        verify(idempotencyService).complete(eq("idem-1"), any(), any());
    }

    @Test
    @DisplayName("Replays cached response for duplicate idempotency key")
    void replaysCachedResponse() {
        InitiatePaymentRequest request = new InitiatePaymentRequest("b-1", "1234567890", new BigDecimal("500.00"), "INR", "RAZORPAY", "idem-1");

        InitiatePaymentResponse cachedResponse = new InitiatePaymentResponse(
                "tx-1", "b-1", "1234567890", new BigDecimal("500.00"), "INR", "RAZORPAY", "order_cached", "PENDING"
        );

        when(idempotencyService.acquireOrReplay(eq("idem-1"), any()))
                .thenReturn(new IdempotencyService.AcquireResult(IdempotencyService.AcquireStatus.REPLAY, cachedResponse));

        InitiatePaymentResponse response = orchestrationService.initiatePayment(request, "idem-1", "u-1");

        assertThat(response).isSameAs(cachedResponse);
        verifyNoInteractions(providerRegistry);
        verify(transactionRepository, never()).save(any());
    }

    @Test
    @DisplayName("Rejects a forged Razorpay signature instead of trusting test-looking values")
    void rejectsForgedRazorpaySignature() {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setId("tx-1");
        tx.setBookingId("b-1");
        tx.setUserId("u-1");
        tx.setPnr("1234567890");
        tx.setAmount(new BigDecimal("500.00"));
        tx.setCurrency("INR");
        tx.setStatus(PaymentStatus.PENDING);
        tx.setProvider("RAZORPAY");
        tx.setProviderTransactionId("order_12345");

        // A real adapter is required: verification must go through actual HMAC checking, and an
        // unconfigured provider must fail closed rather than accept the signature.
        PaymentProviderProperties properties = new PaymentProviderProperties();
        properties.getRazorpay().setKeyId("rzp_test_key");
        properties.getRazorpay().setKeySecret("rzp_test_secret_value");
        RazorpayPaymentProvider razorpay = new RazorpayPaymentProvider(
                properties, mock(ProviderLogService.class), new ObjectMapper());

        when(providerRegistry.getProvider("RAZORPAY")).thenReturn(razorpay);
        when(transactionRepository.findById("tx-1")).thenReturn(java.util.Optional.of(tx));
        when(transactionRepository.save(any(PaymentTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        VerifyPaymentRequest request = new VerifyPaymentRequest("tx-1", "pay_test_999", "sig_mock_abc");

        // Previously this exact input was accepted and marked CAPTURED. It must now be rejected.
        assertThatThrownBy(() -> orchestrationService.verifyPayment("u-1", request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("verification failed");

        assertThat(tx.getStatus()).isEqualTo(PaymentStatus.FAILED);
        verify(outboxService, never()).enqueueEvent(
                eq("PaymentTransaction"), eq("tx-1"), eq("PaymentSucceeded"), any());
    }

    @Test
    @DisplayName("Accepts a genuinely signed Razorpay payment and captures it")
    void acceptsValidlySignedRazorpayPayment() throws Exception {
        String keySecret = "rzp_test_secret_value";
        String orderId = "order_12345";
        String paymentId = "pay_real_999";
        String signature = hmacSha256Hex(orderId + "|" + paymentId, keySecret);

        PaymentTransaction tx = new PaymentTransaction();
        tx.setId("tx-1");
        tx.setBookingId("b-1");
        tx.setUserId("u-1");
        tx.setPnr("1234567890");
        tx.setAmount(new BigDecimal("500.00"));
        tx.setCurrency("INR");
        tx.setStatus(PaymentStatus.PENDING);
        tx.setProvider("RAZORPAY");
        tx.setProviderTransactionId(orderId);

        PaymentProviderProperties properties = new PaymentProviderProperties();
        properties.getRazorpay().setKeyId("rzp_test_key");
        properties.getRazorpay().setKeySecret(keySecret);
        // AUTO capture keeps the test offline: no capture API call is attempted.
        properties.getRazorpay().setCaptureMode("AUTO");

        RazorpayPaymentProvider razorpay = spy(new RazorpayPaymentProvider(
                properties, mock(ProviderLogService.class), new ObjectMapper()));
        // Stub the post-signature confirmation fetch so no network call is made.
        doReturn(new NormalizedTransactionStatus(paymentId, PaymentStatus.CAPTURED,
                new BigDecimal("500.00"), BigDecimal.ZERO, "INR", java.time.Instant.now(), "captured"))
                .when(razorpay).getTransactionStatus(paymentId);

        when(providerRegistry.getProvider("RAZORPAY")).thenReturn(razorpay);
        when(transactionRepository.findById("tx-1")).thenReturn(java.util.Optional.of(tx));
        when(transactionRepository.save(any(PaymentTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        VerifyPaymentRequest request = new VerifyPaymentRequest("tx-1", paymentId, signature);
        PaymentDto dto = orchestrationService.verifyPayment("u-1", request);

        assertThat(dto).isNotNull();
        assertThat(dto.getStatus()).isEqualTo("CAPTURED");
        verify(outboxService).enqueueEvent(
                eq("PaymentTransaction"), eq("tx-1"), eq("PaymentSucceeded"), any());
    }

    /** Mirrors Razorpay's checkout signature: HMAC-SHA256("order_id|payment_id", key_secret). */
    private static String hmacSha256Hex(String data, String secret) throws Exception {
        javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(
                secret.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal(data.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
