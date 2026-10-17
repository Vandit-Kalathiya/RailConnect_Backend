package com.railconnect.payment_service.service.recovery;

import com.railconnect.payment_service.config.PaymentProviderProperties;
import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.RefundStatus;
import com.railconnect.payment_service.domain.state.PaymentStateMachine;
import com.railconnect.payment_service.domain.state.RefundStateMachine;
import com.railconnect.payment_service.entity.PaymentRefund;
import com.railconnect.payment_service.entity.PaymentTransaction;
import com.railconnect.payment_service.provider.NormalizedRefundStatus;
import com.railconnect.payment_service.provider.NormalizedTransactionStatus;
import com.railconnect.payment_service.provider.PaymentProvider;
import com.railconnect.payment_service.provider.PaymentProviderRegistry;
import com.railconnect.payment_service.repository.PaymentRefundRepository;
import com.railconnect.payment_service.repository.PaymentTransactionRepository;
import com.railconnect.payment_service.service.PaymentOutboxService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Scheduled reconciliation job to detect and repair state drift against payment gateways.
 */
@Component
public class ReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationJob.class);

    private final PaymentTransactionRepository transactionRepository;
    private final PaymentRefundRepository refundRepository;
    private final PaymentProviderRegistry providerRegistry;
    private final PaymentOutboxService outboxService;
    private final PaymentProviderProperties properties;

    public ReconciliationJob(PaymentTransactionRepository transactionRepository,
                             PaymentRefundRepository refundRepository,
                             PaymentProviderRegistry providerRegistry,
                             PaymentOutboxService outboxService,
                             PaymentProviderProperties properties) {
        this.transactionRepository = transactionRepository;
        this.refundRepository = refundRepository;
        this.providerRegistry = providerRegistry;
        this.outboxService = outboxService;
        this.properties = properties;
    }

    @Scheduled(fixedRate = 1800000, initialDelay = 120000)
    @Transactional
    public void reconcileTransactionsAndRefunds() {
        log.info("Starting scheduled payment reconciliation run");
        Instant cutoff = Instant.now().minus(Duration.ofMinutes(properties.getReconciliationStaleMinutes()));

        reconcileStaleTransactions(cutoff);
        reconcileStuckRefunds(cutoff);

        log.info("Completed scheduled payment reconciliation run");
    }

    private void reconcileStaleTransactions(Instant cutoff) {
        List<PaymentTransaction> nonTerminal = transactionRepository.findNonTerminalOlderThan(
                PaymentStatus.terminalStatuses().stream().toList(),
                cutoff,
                PageRequest.of(0, 100)
        );

        for (PaymentTransaction tx : nonTerminal) {
            if (tx.getProviderTransactionId() == null || tx.getProvider() == null) {
                continue;
            }
            try {
                PaymentProvider provider = providerRegistry.getProvider(tx.getProvider());
                NormalizedTransactionStatus status = provider.getTransactionStatus(tx.getProviderTransactionId());

                if (status.getStatus() != tx.getStatus()) {
                    log.warn("Reconciliation drift detected for tx {}: DB status={}, Gateway status={}",
                            tx.getId(), tx.getStatus(), status.getStatus());

                    PaymentStatus target = status.getStatus();
                    if (PaymentStateMachine.canTransition(tx.getStatus(), target)) {
                        PaymentStatus newStatus = PaymentStateMachine.transition(tx.getStatus(), target);
                        tx.setStatus(newStatus);

                        if (newStatus == PaymentStatus.CAPTURED) {
                            tx.setCapturedAmount(status.getAmount() != null ? status.getAmount() : tx.getAmount());
                            outboxService.enqueueEvent("PaymentTransaction", tx.getId(), "PaymentSucceeded", Map.of(
                                    "transactionId", tx.getId(),
                                    "bookingId", tx.getBookingId(),
                                    "pnr", tx.getPnr(),
                                    "amount", tx.getAmount()
                            ));
                        } else if (newStatus == PaymentStatus.FAILED) {
                            outboxService.enqueueEvent("PaymentTransaction", tx.getId(), "PaymentFailed", Map.of(
                                    "transactionId", tx.getId(),
                                    "bookingId", tx.getBookingId(),
                                    "pnr", tx.getPnr()
                            ));
                        }

                        tx.setUpdatedAt(Instant.now());
                        transactionRepository.save(tx);
                    }
                }
            } catch (Exception ex) {
                log.error("Failed to reconcile transaction {}: {}", tx.getId(), ex.getMessage());
            }
        }
    }

    private void reconcileStuckRefunds(Instant cutoff) {
        List<PaymentRefund> stuckRefunds = refundRepository.findByStatusAndRequestedAtBefore(
                RefundStatus.REFUND_PROCESSING,
                cutoff,
                PageRequest.of(0, 100)
        );

        for (PaymentRefund refund : stuckRefunds) {
            if (refund.getProviderRefundId() == null) {
                continue;
            }
            try {
                PaymentTransaction tx = refund.getTransaction();
                if (tx == null || tx.getProvider() == null) continue;

                PaymentProvider provider = providerRegistry.getProvider(tx.getProvider());
                NormalizedRefundStatus refStatus = provider.getRefundStatus(refund.getProviderRefundId());

                if (refStatus.getStatus() != refund.getStatus()) {
                    log.warn("Reconciliation refund drift detected for refund {}: DB status={}, Gateway status={}",
                            refund.getId(), refund.getStatus(), refStatus.getStatus());

                    RefundStatus next = RefundStateMachine.transition(refund.getStatus(), refStatus.getStatus());
                    refund.setStatus(next);

                    if (next == RefundStatus.REFUND_COMPLETED) {
                        refund.setCompletedAt(Instant.now());

                        BigDecimal totalRefunded = (tx.getRefundedAmount() != null ? tx.getRefundedAmount() : BigDecimal.ZERO)
                                .add(refund.getAmount());
                        tx.setRefundedAmount(totalRefunded);

                        BigDecimal cap = tx.getCapturedAmount() != null ? tx.getCapturedAmount() : tx.getAmount();
                        if (totalRefunded.compareTo(cap) >= 0) {
                            tx.setStatus(PaymentStatus.REFUNDED);
                        } else {
                            tx.setStatus(PaymentStatus.PARTIALLY_REFUNDED);
                        }
                        tx.setUpdatedAt(Instant.now());
                        transactionRepository.save(tx);

                        outboxService.enqueueEvent("PaymentRefund", refund.getId(), "RefundCompleted", Map.of(
                                "refundId", refund.getId(),
                                "transactionId", tx.getId(),
                                "pnr", tx.getPnr(),
                                "refundedAmount", refund.getAmount(),
                                "totalRefunded", totalRefunded
                        ));
                    }
                    refundRepository.save(refund);
                }
            } catch (Exception ex) {
                log.error("Failed to reconcile refund {}: {}", refund.getId(), ex.getMessage());
            }
        }
    }
}
