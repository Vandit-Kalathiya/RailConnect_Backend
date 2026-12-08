package com.railconnect.insight_service.event.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Transactional operations on outbox rows.
 * <p>
 * Deliberately a separate bean from {@link OutboxPublisherScheduler}. Spring's {@code @Transactional}
 * works through a proxy, so a scheduler calling its own {@code @Transactional} method would bypass
 * the proxy entirely and run with no transaction at all — the annotation would silently do nothing.
 * Keeping these methods on a distinct bean means every call is a genuine proxied call.
 */
@Component
public class OutboxDeliveryTransactions {

    private static final Logger log = LoggerFactory.getLogger(OutboxDeliveryTransactions.class);

    /**
     * Leases a batch of due rows. {@code FOR UPDATE SKIP LOCKED} is what makes this safe with more
     * than one poller: a row locked by another instance is skipped rather than waited on, so
     * instances never publish the same event twice and never block each other. A row whose lease has
     * expired is reclaimed, so a crashed poller does not strand its batch.
     */
    private static final String CLAIM_SQL = """
            UPDATE outbox_event
               SET status = 'IN_PROGRESS',
                   claimed_by = :owner,
                   claimed_at = :now
             WHERE id IN (
                   SELECT id FROM outbox_event
                    WHERE (status = 'PENDING' AND next_attempt_at <= :now)
                       OR (status = 'IN_PROGRESS' AND claimed_at < :leaseCutoff)
                    ORDER BY next_attempt_at ASC, created_at ASC
                    LIMIT :batchSize
                    FOR UPDATE SKIP LOCKED
             )
            """;

    private final OutboxEventRepository outboxRepository;
    private final jakarta.persistence.EntityManager entityManager;

    public OutboxDeliveryTransactions(OutboxEventRepository outboxRepository,
                                      jakarta.persistence.EntityManager entityManager) {
        this.outboxRepository = outboxRepository;
        this.entityManager = entityManager;
    }

    /**
     * Atomically leases a batch of due rows to {@code owner}.
     * <p>
     * Its own transaction, committed before any publishing starts: the lease must be durable so
     * another instance sees these rows as taken, and so a crash mid-publish leaves a reclaimable
     * lease rather than an unclaimed row that two pollers could both send.
     * <p>
     * Uses {@code EntityManager.createNativeQuery} rather than a Spring Data {@code @Modifying}
     * method. The {@code @Modifying} route silently executed zero updates here — the statement never
     * reached the database and no exception was raised — which for a leasing query would mean rows
     * were never claimed and nothing was ever published. The explicit native query is verified
     * against a live PostgreSQL instance by {@code OutboxSchemaIntegrationTest}.
     */
    @Transactional
    public int claimBatch(String owner, Instant now, Instant leaseCutoff, int batchSize) {
        try {
            return entityManager.createNativeQuery(CLAIM_SQL)
                    .setParameter("owner", owner)
                    .setParameter("now", java.sql.Timestamp.from(now))
                    .setParameter("leaseCutoff", java.sql.Timestamp.from(leaseCutoff))
                    .setParameter("batchSize", batchSize)
                    .executeUpdate();
        } catch (Exception ex) {
            log.error("Outbox claim failed: {}", ex.getMessage(), ex);
            return 0;
        }
    }

    /** Rows currently leased by one owner, in claim order. */
    @Transactional(readOnly = true)
    public List<OutboxEventEntity> leasedBy(String owner) {
        return outboxRepository.findByStatusAndClaimedByOrderByCreatedAtAsc(OutboxStatus.IN_PROGRESS, owner);
    }

    /** Marks a row delivered. */
    @Transactional
    public void markPublished(OutboxEventEntity row) {
        row.markPublished();
        outboxRepository.save(row);
    }

    /**
     * Records a failed attempt with backoff, or terminally fails the row once attempts are
     * exhausted. Exhausted rows are retained as {@code FAILED} for operator replay rather than
     * deleted, so a failure stays visible instead of becoming silent data loss.
     */
    @Transactional
    public void recordFailure(OutboxEventEntity row, String error, int maxAttempts,
                              java.util.function.IntFunction<java.time.Duration> backoffFor) {
        if (row.getAttempts() + 1 >= maxAttempts) {
            row.markFailed(error);
            outboxRepository.save(row);
            log.error("Outbox event {} ({}) permanently failed after {} attempts: {}",
                    row.getId(), row.getEventType(), row.getAttempts() + 1, error);
            return;
        }

        Instant nextAttempt = Instant.now().plus(backoffFor.apply(row.getAttempts() + 1));
        row.recordFailure(error, nextAttempt);
        outboxRepository.save(row);
        log.warn("Outbox event {} ({}) attempt {} failed; retrying at {}: {}",
                row.getId(), row.getEventType(), row.getAttempts(), nextAttempt, error);
    }

    /** @return rows awaiting delivery, for health reporting. */
    @Transactional(readOnly = true)
    public long pendingCount() {
        return outboxRepository.countByStatus(OutboxStatus.PENDING);
    }

    /** @return rows that exhausted their retries, for health reporting and operator replay. */
    @Transactional(readOnly = true)
    public long failedCount() {
        return outboxRepository.countByStatus(OutboxStatus.FAILED);
    }
}
