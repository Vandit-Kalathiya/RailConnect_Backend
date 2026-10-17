package com.railconnect.payment_service;

import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.RefundStatus;
import com.railconnect.payment_service.domain.money.MoneyUtils;
import com.railconnect.payment_service.domain.state.PaymentStateMachine;
import com.railconnect.payment_service.domain.state.RefundStateMachine;
import com.railconnect.payment_service.dto.InitiatePaymentRequest;
import com.railconnect.payment_service.dto.InitiatePaymentResponse;
import com.railconnect.payment_service.dto.RefundRequest;
import com.railconnect.payment_service.entity.PaymentRefund;
import com.railconnect.payment_service.entity.PaymentTransaction;
import com.railconnect.payment_service.exception.IdempotencyKeyReuseMismatchException;
import com.railconnect.payment_service.exception.InvalidStateTransitionException;
import com.railconnect.payment_service.exception.InvalidWebhookSignatureException;
import com.railconnect.payment_service.exception.RefundNotAllowedException;
import com.railconnect.payment_service.provider.NormalizedPaymentResult;
import com.railconnect.payment_service.provider.PaymentProvider;
import com.railconnect.payment_service.provider.PaymentProviderRegistry;
import com.railconnect.payment_service.provider.ProviderCapabilities;
import com.railconnect.payment_service.repository.PaymentRefundRepository;
import com.railconnect.payment_service.repository.PaymentTransactionRepository;
import com.railconnect.payment_service.repository.WebhookEventRepository;
import com.railconnect.payment_service.service.IdempotencyService;
import com.railconnect.payment_service.service.PaymentOrchestrationService;
import com.railconnect.payment_service.service.PaymentOutboxService;
import com.railconnect.payment_service.service.RefundOrchestrator;
import com.railconnect.payment_service.service.WebhookIngestionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EdgeCaseIntegrationTest {

    @Mock
    private PaymentTransactionRepository transactionRepository;

    @Mock
    private PaymentRefundRepository refundRepository;

    @Mock
    private WebhookEventRepository webhookEventRepository;

    @Mock
    private PaymentProviderRegistry providerRegistry;

    @Mock
    private IdempotencyService idempotencyService;

    @Mock
    private PaymentOutboxService outboxService;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Mock
    private PaymentProvider razorpayProvider;

    private PaymentOrchestrationService orchestrationService;
    private RefundOrchestrator refundOrchestrator;
    private WebhookIngestionService webhookIngestionService;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        orchestrationService = new PaymentOrchestrationService(
                transactionRepository,
                providerRegistry,
                idempotencyService,
                outboxService
        );

        refundOrchestrator = new RefundOrchestrator(
                transactionRepository,
                refundRepository,
                providerRegistry,
                outboxService,
                redisTemplate
        );

        webhookIngestionService = new WebhookIngestionService(
                providerRegistry,
                webhookEventRepository,
                transactionRepository,
                refundRepository,
                outboxService,
                kafkaTemplate
        );
    }

    @Test
    @DisplayName("Edge Case B1: Idempotency key reused with modified payload throws conflict exception")
    void edgeCaseB1_idempotencyKeyReuseMismatch() {
        when(idempotencyService.acquireOrReplay(eq("idem-key-99"), any()))
                .thenThrow(new IdempotencyKeyReuseMismatchException("idem-key-99"));

        InitiatePaymentRequest request = new InitiatePaymentRequest(
                "b-1", "1234567890", new BigDecimal("750.00"), "INR", "RAZORPAY", "idem-key-99"
        );

        assertThatThrownBy(() -> orchestrationService.initiatePayment(request, "idem-key-99", "u-1"))
                .isInstanceOf(IdempotencyKeyReuseMismatchException.class);
    }

    @Test
    @DisplayName("Edge Case D1: Webhook signature tampering is rejected before database mutation")
    void edgeCaseD1_invalidWebhookSignature() {
        when(providerRegistry.getProvider("RAZORPAY")).thenReturn(razorpayProvider);
        when(razorpayProvider.verifyWebhookSignature(any(), any())).thenReturn(false);

        assertThatThrownBy(() -> webhookIngestionService.ingestWebhook("RAZORPAY", "{}".getBytes(), Map.of()))
                .isInstanceOf(InvalidWebhookSignatureException.class);

        verifyNoInteractions(webhookEventRepository);
    }

    @Test
    @DisplayName("Edge Case C1: Double refund on completed transaction is blocked by remaining refundable validation")
    void edgeCaseC1_doubleRefundBlocked() {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setId("tx-full");
        tx.setStatus(PaymentStatus.REFUNDED);
        tx.setAmount(new BigDecimal("1000.00"));
        tx.setCapturedAmount(new BigDecimal("1000.00"));
        tx.setRefundedAmount(new BigDecimal("1000.00"));

        when(transactionRepository.findById("tx-full")).thenReturn(Optional.of(tx));

        RefundRequest request = new RefundRequest("tx-full", "1234567890", new BigDecimal("100.00"), "Duplicate refund");

        assertThatThrownBy(() -> refundOrchestrator.requestRefund(request, "ADMIN", "idem-rfnd-double"))
                .isInstanceOf(RefundNotAllowedException.class);
    }

    @Test
    @DisplayName("Edge Case A4: Webhook deduplication returns DUPLICATE without reprocessing")
    void edgeCaseA4_webhookDeduplication() {
        when(providerRegistry.getProvider("RAZORPAY")).thenReturn(razorpayProvider);
        when(razorpayProvider.verifyWebhookSignature(any(), any())).thenReturn(true);
        when(razorpayProvider.getProviderType()).thenReturn(com.railconnect.payment_service.domain.PaymentProviderType.RAZORPAY);

        com.railconnect.payment_service.provider.NormalizedWebhookEvent event =
                new com.railconnect.payment_service.provider.NormalizedWebhookEvent(
                        "payment.captured", "evt_duplicate", "pay_abc", null,
                        new BigDecimal("1000.00"), "INR", PaymentStatus.CAPTURED, null, Map.of(), java.time.Instant.now()
                );
        when(razorpayProvider.parseWebhookEvent(any(), any())).thenReturn(event);

        com.railconnect.payment_service.entity.WebhookEvent existing = new com.railconnect.payment_service.entity.WebhookEvent();
        existing.setProviderEventId("evt_duplicate");
        when(webhookEventRepository.findByProviderAndProviderEventId("RAZORPAY", "evt_duplicate"))
                .thenReturn(Optional.of(existing));

        String result = webhookIngestionService.ingestWebhook("RAZORPAY", "{}".getBytes(), Map.of());

        assertThat(result).isEqualTo("DUPLICATE");
        verify(webhookEventRepository, never()).saveAndFlush(any());
        verifyNoInteractions(kafkaTemplate);
    }

    @Test
    @DisplayName("Edge Case A3: Cannot transition directly from FAILED to CAPTURED")
    void edgeCaseA3_failedToCapturedForbidden() {
        assertThat(PaymentStateMachine.canTransition(PaymentStatus.FAILED, PaymentStatus.CAPTURED)).isFalse();
        assertThatThrownBy(() -> PaymentStateMachine.transition(PaymentStatus.FAILED, PaymentStatus.CAPTURED))
                .isInstanceOf(InvalidStateTransitionException.class);
    }
}
