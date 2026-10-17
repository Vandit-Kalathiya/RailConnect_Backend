package com.railconnect.payment_service.service;

import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.RefundStatus;
import com.railconnect.payment_service.dto.RefundDto;
import com.railconnect.payment_service.dto.RefundRequest;
import com.railconnect.payment_service.entity.PaymentRefund;
import com.railconnect.payment_service.entity.PaymentTransaction;
import com.railconnect.payment_service.exception.RefundNotAllowedException;
import com.railconnect.payment_service.provider.NormalizedRefundResult;
import com.railconnect.payment_service.provider.PaymentProvider;
import com.railconnect.payment_service.provider.PaymentProviderRegistry;
import com.railconnect.payment_service.repository.PaymentRefundRepository;
import com.railconnect.payment_service.repository.PaymentTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RefundOrchestratorTest {

    @Mock
    private PaymentTransactionRepository transactionRepository;

    @Mock
    private PaymentRefundRepository refundRepository;

    @Mock
    private PaymentProviderRegistry providerRegistry;

    @Mock
    private PaymentOutboxService outboxService;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private PaymentProvider razorpayProvider;

    private RefundOrchestrator refundOrchestrator;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        refundOrchestrator = new RefundOrchestrator(
                transactionRepository,
                refundRepository,
                providerRegistry,
                outboxService,
                redisTemplate
        );
    }

    @Test
    @DisplayName("Rejects refund if transaction is not in refundable state")
    void rejectsNonRefundableState() {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setId("tx-1");
        tx.setStatus(PaymentStatus.PENDING);
        tx.setAmount(new BigDecimal("1000.00"));

        when(transactionRepository.findById("tx-1")).thenReturn(Optional.of(tx));

        RefundRequest request = new RefundRequest("tx-1", "1234567890", new BigDecimal("500.00"), "User Request");

        assertThatThrownBy(() -> refundOrchestrator.requestRefund(request, "ADMIN", "idem-r1"))
                .isInstanceOf(RefundNotAllowedException.class);
    }

    @Test
    @DisplayName("Rejects refund if requested amount exceeds remaining refundable amount")
    void rejectsOverRefund() {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setId("tx-1");
        tx.setStatus(PaymentStatus.CAPTURED);
        tx.setAmount(new BigDecimal("1000.00"));
        tx.setCapturedAmount(new BigDecimal("1000.00"));
        tx.setRefundedAmount(new BigDecimal("800.00")); // only 200 remaining

        when(transactionRepository.findById("tx-1")).thenReturn(Optional.of(tx));

        RefundRequest request = new RefundRequest("tx-1", "1234567890", new BigDecimal("300.00"), "User Request");

        assertThatThrownBy(() -> refundOrchestrator.requestRefund(request, "ADMIN", "idem-r1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds remaining refundable balance");
    }

    @Test
    @DisplayName("Successfully processes full refund: moves tx to REFUNDED and creates outbox events")
    void fullRefundSuccess() {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setId("tx-1");
        tx.setStatus(PaymentStatus.CAPTURED);
        tx.setAmount(new BigDecimal("1000.00"));
        tx.setCapturedAmount(new BigDecimal("1000.00"));
        tx.setRefundedAmount(BigDecimal.ZERO);
        tx.setCurrency("INR");
        tx.setProvider("RAZORPAY");
        tx.setProviderTransactionId("pay_123");

        when(transactionRepository.findById("tx-1")).thenReturn(Optional.of(tx));
        when(providerRegistry.getProvider("RAZORPAY")).thenReturn(razorpayProvider);

        NormalizedRefundResult refundResult = new NormalizedRefundResult(
                "rfnd_999",
                RefundStatus.REFUND_COMPLETED,
                new BigDecimal("1000.00"),
                "INR",
                Map.of("id", "rfnd_999")
        );
        when(razorpayProvider.refundPayment(any())).thenReturn(refundResult);

        RefundRequest request = new RefundRequest("tx-1", "1234567890", new BigDecimal("1000.00"), "Full Refund");
        RefundDto dto = refundOrchestrator.requestRefund(request, "ADMIN", "idem-r1");

        assertThat(dto).isNotNull();
        assertThat(dto.getGatewayRefundId()).isEqualTo("rfnd_999");
        assertThat(dto.getStatus()).isEqualTo("REFUND_COMPLETED");

        // Verify transaction updated to REFUNDED
        assertThat(tx.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(tx.getRefundedAmount()).isEqualByComparingTo("1000.00");

        // Verify outbox events enqueued
        verify(outboxService).enqueueEvent(eq("PaymentRefund"), any(), eq("RefundInitiated"), any());
        verify(outboxService).enqueueEvent(eq("PaymentRefund"), any(), eq("RefundCompleted"), any());
    }

    @Test
    @DisplayName("Processes partial refund: moves tx to PARTIALLY_REFUNDED")
    void partialRefundSuccess() {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setId("tx-1");
        tx.setStatus(PaymentStatus.CAPTURED);
        tx.setAmount(new BigDecimal("1000.00"));
        tx.setCapturedAmount(new BigDecimal("1000.00"));
        tx.setRefundedAmount(BigDecimal.ZERO);
        tx.setCurrency("INR");
        tx.setProvider("RAZORPAY");
        tx.setProviderTransactionId("pay_123");

        when(transactionRepository.findById("tx-1")).thenReturn(Optional.of(tx));
        when(providerRegistry.getProvider("RAZORPAY")).thenReturn(razorpayProvider);

        NormalizedRefundResult refundResult = new NormalizedRefundResult(
                "rfnd_partial",
                RefundStatus.REFUND_COMPLETED,
                new BigDecimal("400.00"),
                "INR",
                Map.of("id", "rfnd_partial")
        );
        when(razorpayProvider.refundPayment(any())).thenReturn(refundResult);

        RefundRequest request = new RefundRequest("tx-1", "1234567890", new BigDecimal("400.00"), "Partial Cancellation");
        RefundDto dto = refundOrchestrator.requestRefund(request, "ADMIN", "idem-r2");

        assertThat(dto.getStatus()).isEqualTo("REFUND_COMPLETED");
        assertThat(tx.getStatus()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
        assertThat(tx.getRefundedAmount()).isEqualByComparingTo("400.00");
    }
}
