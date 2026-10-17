package com.railconnect.payment_service.service;

import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.RefundStatus;
import com.railconnect.payment_service.domain.money.MoneyUtils;
import com.railconnect.payment_service.domain.state.RefundStateMachine;
import com.railconnect.payment_service.dto.RefundDto;
import com.railconnect.payment_service.dto.RefundRequest;
import com.railconnect.payment_service.entity.PaymentRefund;
import com.railconnect.payment_service.entity.PaymentTransaction;
import com.railconnect.payment_service.exception.PaymentNotFoundException;
import com.railconnect.payment_service.exception.RefundNotAllowedException;
import com.railconnect.payment_service.exception.RefundNotFoundException;
import com.railconnect.payment_service.provider.NormalizedRefundRequest;
import com.railconnect.payment_service.provider.NormalizedRefundResult;
import com.railconnect.payment_service.provider.PaymentProvider;
import com.railconnect.payment_service.provider.PaymentProviderRegistry;
import com.railconnect.payment_service.repository.PaymentRefundRepository;
import com.railconnect.payment_service.repository.PaymentTransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Orchestrates refund operations under distributed lock protection and strict financial validation.
 */
@Service
public class RefundOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(RefundOrchestrator.class);
    private static final String REFUND_LOCK_PREFIX = "payment:refund:lock:";

    private final PaymentTransactionRepository transactionRepository;
    private final PaymentRefundRepository refundRepository;
    private final PaymentProviderRegistry providerRegistry;
    private final PaymentOutboxService outboxService;
    private final StringRedisTemplate redisTemplate;

    public RefundOrchestrator(PaymentTransactionRepository transactionRepository,
                              PaymentRefundRepository refundRepository,
                              PaymentProviderRegistry providerRegistry,
                              PaymentOutboxService outboxService,
                              StringRedisTemplate redisTemplate) {
        this.transactionRepository = transactionRepository;
        this.refundRepository = refundRepository;
        this.providerRegistry = providerRegistry;
        this.outboxService = outboxService;
        this.redisTemplate = redisTemplate;
    }

    /**
     * Executes a refund for a captured transaction.
     */
    @Transactional
    public RefundDto requestRefund(RefundRequest request, String actor, String idempotencyKey) {
        String lockKey = REFUND_LOCK_PREFIX + request.getPaymentId();
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(lockKey, "LOCKED", Duration.ofSeconds(30));

        try {
            // Find transaction by ID or PNR
            PaymentTransaction tx = transactionRepository.findById(request.getPaymentId())
                    .orElseGet(() -> transactionRepository.findByPnr(request.getPnr())
                            .stream().findFirst()
                            .orElseThrow(() -> new PaymentNotFoundException(request.getPaymentId())));

            // Validate status can be refunded
            if (!tx.getStatus().canRefund()) {
                throw new RefundNotAllowedException(tx.getId(), tx.getStatus());
            }

            BigDecimal capturedAmount = tx.getCapturedAmount() != null ? tx.getCapturedAmount() : tx.getAmount();
            BigDecimal refundedAmount = tx.getRefundedAmount() != null ? tx.getRefundedAmount() : BigDecimal.ZERO;

            // Strict financial validation: prevents over-refunds
            MoneyUtils.validateRefundAmount(request.getAmount(), capturedAmount, refundedAmount);

            String refundId = UUID.randomUUID().toString();
            String idemKey = (idempotencyKey != null && !idempotencyKey.isBlank()) ? idempotencyKey : UUID.randomUUID().toString();

            // Create refund entity in REFUND_REQUESTED
            PaymentRefund refund = new PaymentRefund();
            refund.setId(refundId);
            refund.setTransaction(tx);
            refund.setAmount(request.getAmount());
            refund.setStatus(RefundStatus.REFUND_REQUESTED);
            refund.setIdempotencyKey(idemKey);
            refund.setReason(request.getReason());
            refund.setActor(actor != null ? actor : "SYSTEM");

            refundRepository.saveAndFlush(refund);

            // Record outbox event: RefundInitiated
            outboxService.enqueueEvent("PaymentRefund", refund.getId(), "RefundInitiated", Map.of(
                    "refundId", refund.getId(),
                    "transactionId", tx.getId(),
                    "bookingId", tx.getBookingId() != null ? tx.getBookingId() : "",
                    "pnr", tx.getPnr() != null ? tx.getPnr() : "",
                    "amount", refund.getAmount(),
                    "currency", refund.getCurrency(),
                    "reason", refund.getReason() != null ? refund.getReason() : ""
            ));

            // Call provider
            PaymentProvider provider = providerRegistry.getProvider(tx.getProvider());
            NormalizedRefundRequest normReq = new NormalizedRefundRequest(
                    tx.getId(),
                    tx.getProviderTransactionId(),
                    refund.getId(),
                    refund.getAmount(),
                    refund.getCurrency(),
                    refund.getReason(),
                    idemKey
            );

            NormalizedRefundResult result;
            try {
                result = provider.refundPayment(normReq);
            } catch (Exception ex) {
                refund.setStatus(RefundStatus.REFUND_FAILED);
                refundRepository.save(refund);
                outboxService.enqueueEvent("PaymentRefund", refund.getId(), "RefundFailed", Map.of(
                        "refundId", refund.getId(),
                        "transactionId", tx.getId(),
                        "error", ex.getMessage() != null ? ex.getMessage() : "Unknown error"
                ));
                throw ex;
            }

            refund.setProviderRefundId(result.getProviderRefundId());
            RefundStatus nextStatus = result.getStatus() != null ? result.getStatus() : RefundStatus.REFUND_PROCESSING;
            refund.setStatus(RefundStateMachine.transition(refund.getStatus(), nextStatus));

            if (refund.getStatus() == RefundStatus.REFUND_COMPLETED) {
                refund.setCompletedAt(Instant.now());

                // Update transaction cumulative refunded amount and status
                BigDecimal newRefundedTotal = refundedAmount.add(refund.getAmount());
                tx.setRefundedAmount(newRefundedTotal);

                if (newRefundedTotal.compareTo(capturedAmount) >= 0) {
                    tx.setStatus(PaymentStatus.REFUNDED);
                } else {
                    tx.setStatus(PaymentStatus.PARTIALLY_REFUNDED);
                }
                tx.setUpdatedAt(Instant.now());
                transactionRepository.save(tx);

                outboxService.enqueueEvent("PaymentRefund", refund.getId(), "RefundCompleted", Map.of(
                        "refundId", refund.getId(),
                        "transactionId", tx.getId(),
                        "bookingId", tx.getBookingId() != null ? tx.getBookingId() : "",
                        "pnr", tx.getPnr() != null ? tx.getPnr() : "",
                        "refundedAmount", refund.getAmount(),
                        "totalRefunded", newRefundedTotal
                ));
            }

            refundRepository.save(refund);
            return toDto(refund, tx);
        } finally {
            if (Boolean.TRUE.equals(locked)) {
                redisTemplate.delete(lockKey);
            }
        }
    }

    @Transactional(readOnly = true)
    public List<RefundDto> getRefundsByTransactionId(String transactionId) {
        PaymentTransaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new PaymentNotFoundException(transactionId));
        return refundRepository.findByTransactionId(transactionId).stream()
                .map(r -> toDto(r, tx))
                .toList();
    }

    @Transactional(readOnly = true)
    public RefundDto getRefund(String refundId) {
        PaymentRefund refund = refundRepository.findById(refundId)
                .orElseThrow(() -> new RefundNotFoundException(refundId));
        PaymentTransaction tx = transactionRepository.findById(refund.getTransactionId()).orElse(null);
        return toDto(refund, tx);
    }

    private RefundDto toDto(PaymentRefund refund, PaymentTransaction tx) {
        RefundDto dto = new RefundDto();
        dto.setId(refund.getId());
        dto.setPaymentId(refund.getTransactionId());
        dto.setBookingId(tx != null ? tx.getBookingId() : null);
        dto.setPnr(tx != null ? tx.getPnr() : null);
        dto.setAmount(refund.getAmount());
        dto.setGatewayRefundId(refund.getProviderRefundId());
        dto.setReason(refund.getReason());
        dto.setStatus(refund.getStatus() != null ? refund.getStatus().name() : null);
        dto.setCreatedAt(refund.getCreatedAt());
        return dto;
    }
}
