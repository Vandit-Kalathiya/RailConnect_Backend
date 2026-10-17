package com.railconnect.payment_service.service.recovery;

import com.railconnect.payment_service.config.PaymentProviderProperties;
import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.state.PaymentStateMachine;
import com.railconnect.payment_service.entity.PaymentTransaction;
import com.railconnect.payment_service.provider.NormalizedTransactionStatus;
import com.railconnect.payment_service.provider.PaymentProvider;
import com.railconnect.payment_service.provider.PaymentProviderRegistry;
import com.railconnect.payment_service.repository.PaymentTransactionRepository;
import com.railconnect.payment_service.service.PaymentOutboxService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Sweeps expired pending transactions that were abandoned without completion.
 */
@Component
public class PaymentExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(PaymentExpiryJob.class);

    private final PaymentTransactionRepository transactionRepository;
    private final PaymentProviderRegistry providerRegistry;
    private final PaymentOutboxService outboxService;
    private final PaymentProviderProperties properties;

    public PaymentExpiryJob(PaymentTransactionRepository transactionRepository,
                            PaymentProviderRegistry providerRegistry,
                            PaymentOutboxService outboxService,
                            PaymentProviderProperties properties) {
        this.transactionRepository = transactionRepository;
        this.providerRegistry = providerRegistry;
        this.outboxService = outboxService;
        this.properties = properties;
    }

    @Scheduled(fixedRate = 300000, initialDelay = 60000)
    @Transactional
    public void sweepExpiredPayments() {
        Instant cutoff = Instant.now().minus(Duration.ofMinutes(properties.getExpiryTtlMinutes()));
        List<PaymentTransaction> staleList = transactionRepository.findByStatusAndCreatedAtBefore(
                PaymentStatus.PENDING, cutoff, PageRequest.of(0, 100));

        if (staleList.isEmpty()) {
            return;
        }

        log.info("Found {} abandoned PENDING transactions to expire", staleList.size());

        for (PaymentTransaction tx : staleList) {
            try {
                if (tx.getProviderTransactionId() != null && tx.getProvider() != null) {
                    try {
                        PaymentProvider provider = providerRegistry.getProvider(tx.getProvider());
                        NormalizedTransactionStatus status = provider.getTransactionStatus(tx.getProviderTransactionId());

                        if (status.getStatus() == PaymentStatus.CAPTURED) {
                            log.info("Transaction {} was actually captured on provider; rescuing", tx.getId());
                            tx.setStatus(PaymentStateMachine.transition(tx.getStatus(), PaymentStatus.CAPTURED));
                            tx.setCapturedAmount(tx.getAmount());
                            outboxService.enqueueEvent("PaymentTransaction", tx.getId(), "PaymentSucceeded", Map.of(
                                    "transactionId", tx.getId(),
                                    "bookingId", tx.getBookingId(),
                                    "pnr", tx.getPnr(),
                                    "amount", tx.getAmount()
                            ));
                            tx.setUpdatedAt(Instant.now());
                            transactionRepository.save(tx);
                            continue;
                        }
                    } catch (Exception ex) {
                        log.warn("Could not query provider status during expiry check for tx {}: {}", tx.getId(), ex.getMessage());
                    }
                }

                tx.setStatus(PaymentStateMachine.transition(tx.getStatus(), PaymentStatus.EXPIRED));
                tx.setUpdatedAt(Instant.now());
                transactionRepository.save(tx);

                outboxService.enqueueEvent("PaymentTransaction", tx.getId(), "PaymentExpired", Map.of(
                        "transactionId", tx.getId(),
                        "bookingId", tx.getBookingId(),
                        "pnr", tx.getPnr()
                ));
            } catch (Exception ex) {
                log.error("Failed to expire transaction {}: {}", tx.getId(), ex.getMessage());
            }
        }
    }
}
