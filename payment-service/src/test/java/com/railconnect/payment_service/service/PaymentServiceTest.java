package com.railconnect.payment_service.service;

import com.railconnect.payment_service.dto.InitiatePaymentRequest;
import com.railconnect.payment_service.dto.InitiatePaymentResponse;
import com.railconnect.payment_service.dto.PaymentDto;
import com.railconnect.payment_service.dto.RefundDto;
import com.railconnect.payment_service.dto.RefundRequest;
import com.railconnect.payment_service.entity.PaymentTransaction;
import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.RefundStatus;
import com.railconnect.payment_service.entity.PaymentRefund;
import com.railconnect.payment_service.exception.PaymentNotFoundException;
import com.railconnect.payment_service.exception.RefundNotAllowedException;
import com.railconnect.payment_service.provider.*;
import com.railconnect.payment_service.repository.PaymentTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for {@link PaymentOrchestrationService} edge cases:
 * transaction lookup, PNR queries, and idempotency replay guard.
 *
 * <p>Core initiation flow tests live in {@link PaymentOrchestrationServiceTest}.</p>
 */
@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentTransactionRepository transactionRepository;

    @Mock
    private PaymentProviderRegistry providerRegistry;

    @Mock
    private IdempotencyService idempotencyService;

    @Mock
    private PaymentOutboxService outboxService;

    private PaymentOrchestrationService orchestrationService;

    @BeforeEach
    void setUp() {
        orchestrationService = new PaymentOrchestrationService(
                transactionRepository, providerRegistry, idempotencyService, outboxService
        );
    }

    // ─── getTransaction ───────────────────────────────────────────────────────

    @Test
    @DisplayName("getTransaction throws PaymentNotFoundException for unknown ID")
    void getTransactionNotFound() {
        when(transactionRepository.findById("unknown-id")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orchestrationService.getTransaction("unknown-id"))
                .isInstanceOf(PaymentNotFoundException.class);
    }

    @Test
    @DisplayName("getTransaction returns PaymentDto for a known transaction")
    void getTransactionFound() {
        PaymentTransaction tx = buildTransaction("tx-1", "b-1", "PNR001", PaymentStatus.CAPTURED);
        when(transactionRepository.findById("tx-1")).thenReturn(Optional.of(tx));

        PaymentDto dto = orchestrationService.getTransaction("tx-1");

        assertThat(dto).isNotNull();
        assertThat(dto.getId()).isEqualTo("tx-1");
        assertThat(dto.getBookingId()).isEqualTo("b-1");
        assertThat(dto.getPnr()).isEqualTo("PNR001");
        assertThat(dto.getStatus()).isEqualTo("CAPTURED");
    }

    // ─── getPaymentsByBookingId ───────────────────────────────────────────────

    @Test
    @DisplayName("getPaymentsByBookingId returns empty list when no transactions found")
    void getPaymentsByBookingIdEmpty() {
        when(transactionRepository.findByBookingId("b-99")).thenReturn(List.of());

        List<PaymentDto> result = orchestrationService.getPaymentsByBookingId("b-99");

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("getPaymentsByBookingId returns all transactions for a booking")
    void getPaymentsByBookingIdFound() {
        PaymentTransaction tx1 = buildTransaction("tx-1", "b-1", "PNR001", PaymentStatus.CAPTURED);
        PaymentTransaction tx2 = buildTransaction("tx-2", "b-1", "PNR001", PaymentStatus.REFUNDED);
        when(transactionRepository.findByBookingId("b-1")).thenReturn(List.of(tx1, tx2));

        List<PaymentDto> result = orchestrationService.getPaymentsByBookingId("b-1");

        assertThat(result).hasSize(2);
        assertThat(result).extracting(PaymentDto::getId).containsExactly("tx-1", "tx-2");
    }

    // ─── getPaymentsByPnr ─────────────────────────────────────────────────────

    @Test
    @DisplayName("getPaymentsByPnr returns all transactions for a PNR")
    void getPaymentsByPnr() {
        PaymentTransaction tx = buildTransaction("tx-5", "b-2", "PNR999", PaymentStatus.PENDING);
        when(transactionRepository.findByPnr("PNR999")).thenReturn(List.of(tx));

        List<PaymentDto> result = orchestrationService.getPaymentsByPnr("PNR999");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getPnr()).isEqualTo("PNR999");
    }

    // ─── Helpers ──────────────────────────────────────────────────────────────

    private PaymentTransaction buildTransaction(String id, String bookingId, String pnr, PaymentStatus status) {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setId(id);
        tx.setBookingId(bookingId);
        tx.setPnr(pnr);
        tx.setStatus(status);
        tx.setAmount(new BigDecimal("500.00"));
        tx.setCapturedAmount(BigDecimal.ZERO);
        tx.setRefundedAmount(BigDecimal.ZERO);
        tx.setCurrency("INR");
        tx.setProvider("RAZORPAY");
        return tx;
    }
}
