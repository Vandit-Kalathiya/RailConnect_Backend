package com.railconnect.insight_service.event.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Delivers outbox rows to Kafka.
 * <p>
 * Polls for due rows, leases a batch atomically, publishes each one and records the outcome. The
 * lease is what makes this safe to run on several instances at once: the claim query uses
 * {@code FOR UPDATE SKIP LOCKED}, so two pollers never pick up the same row, and a row whose lease
 * expires (because its owner crashed) is reclaimed by the next poll.
 * <p>
 * Delivery is at-least-once. A crash after the Kafka send but before {@code markPublished} causes a
 * redelivery, which is the correct trade: consumers dedupe on {@code eventId}, whereas an
 * at-most-once design would lose events — the defect this class exists to fix.
 * <p>
 * All database work is delegated to {@link OutboxDeliveryTransactions}. Transactional methods must
 * live on another bean: a self-invocation would bypass Spring's proxy and run with no transaction.
 */
@Component
@ConditionalOnProperty(name = "railconnect.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxPublisherScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisherScheduler.class);

    /** Identifies this instance in the lease, so a stale claim can be traced to its owner. */
    private final String instanceId = "insight-" + UUID.randomUUID();

    private final OutboxDeliveryTransactions transactions;
    private final OutboxMessagePublisher publisher;

    private final int batchSize;
    private final Duration leaseDuration;
    private final int maxAttempts;
    private final Duration initialBackoff;
    private final Duration maxBackoff;

    public OutboxPublisherScheduler(
            OutboxDeliveryTransactions transactions,
            OutboxMessagePublisher publisher,
            @Value("${railconnect.outbox.batch-size:50}") int batchSize,
            @Value("${railconnect.outbox.lease-duration:PT2M}") Duration leaseDuration,
            @Value("${railconnect.outbox.max-attempts:8}") int maxAttempts,
            @Value("${railconnect.outbox.initial-backoff:PT5S}") Duration initialBackoff,
            @Value("${railconnect.outbox.max-backoff:PT10M}") Duration maxBackoff) {
        this.transactions = transactions;
        this.publisher = publisher;
        this.batchSize = batchSize;
        this.leaseDuration = leaseDuration;
        this.maxAttempts = maxAttempts;
        this.initialBackoff = initialBackoff;
        this.maxBackoff = maxBackoff;
    }

    /**
     * Claims and delivers one batch. Runs on a fixed delay so a slow batch cannot overlap with the
     * next poll and double-claim.
     */
    @Scheduled(fixedDelayString = "${railconnect.outbox.poll-interval-ms:2000}")
    public void publishPendingEvents() {
        Instant now = Instant.now();
        Instant leaseCutoff = now.minus(leaseDuration);

        int claimed = transactions.claimBatch(instanceId, now, leaseCutoff, batchSize);
        if (claimed == 0) {
            return;
        }

        List<OutboxEventEntity> batch = transactions.leasedBy(instanceId);

        int published = 0;
        int deferredOrFailed = 0;
        for (OutboxEventEntity row : batch) {
            if (deliver(row)) {
                published++;
            } else {
                deferredOrFailed++;
            }
        }
        log.info("Outbox poll: claimed={}, published={}, deferredOrFailed={}",
                claimed, published, deferredOrFailed);
    }

    /**
     * Publishes one row and records the outcome.
     *
     * @return true when the row was delivered or terminally failed (i.e. it left the claim queue).
     */
    private boolean deliver(OutboxEventEntity row) {
        try {
            publisher.publish(row);
            transactions.markPublished(row);
            return true;
        } catch (Exception ex) {
            String message = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
            transactions.recordFailure(row, message, maxAttempts, this::backoffFor);
            return false;
        }
    }

    /** Exponential backoff capped at the configured ceiling. */
    Duration backoffFor(int attempt) {
        // Shifting is clamped because 1L << attempt overflows for large attempt counts and would
        // produce a negative multiplier, i.e. a retry scheduled in the past.
        long multiplier = 1L << Math.min(Math.max(attempt - 1, 0), 20);
        Duration backoff = initialBackoff.multipliedBy(multiplier);
        return backoff.compareTo(maxBackoff) > 0 ? maxBackoff : backoff;
    }

    /** @return rows awaiting delivery, for health reporting. */
    public long pendingCount() {
        return transactions.pendingCount();
    }

    /** @return rows that exhausted their retries, for health reporting and operator replay. */
    public long failedCount() {
        return transactions.failedCount();
    }

    /** Exposed so a health indicator can report the lease owner for diagnostics. */
    String instanceId() {
        return instanceId;
    }
}
