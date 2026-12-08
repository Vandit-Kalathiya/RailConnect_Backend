package com.railconnect.insight_service.engagement.activity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Durable, transactional idempotency for consumed events.
 * <p>
 * Two layers, deliberately:
 * <ul>
 *   <li><b>Redis</b> ({@link IdempotencyGuard}) is a cheap fast path that avoids a database round
 *       trip on the common redelivery case.</li>
 *   <li><b>PostgreSQL</b> (this class) is the authority, because it can commit in the same
 *       transaction as the projection writes. Redis cannot, so on its own it could never make
 *       "projection applied" and "event recorded" atomic — a crash between the two would either
 *       duplicate or drop the work.</li>
 * </ul>
 * Redis is therefore only a hint. A miss falls through to the database, which is what actually
 * decides.
 */
@Component
public class ProcessedEventInbox {

    private static final Logger log = LoggerFactory.getLogger(ProcessedEventInbox.class);

    private final ProcessedEventRepository repository;
    private final IdempotencyGuard redisGuard;

    public ProcessedEventInbox(ProcessedEventRepository repository, IdempotencyGuard redisGuard) {
        this.repository = repository;
        this.redisGuard = redisGuard;
    }

    /**
     * @return true when this event has already been processed by this consumer group.
     *         Redis is consulted first; a database check is the fallback and the authority.
     */
    @Transactional(readOnly = true)
    public boolean isAlreadyProcessed(String eventId, String consumerGroup) {
        if (eventId == null) {
            return false;
        }
        if (redisGuard.isAlreadyProcessed(eventId)) {
            return true;
        }
        try {
            return repository.existsByEventIdAndConsumerGroup(eventId, consumerGroup);
        } catch (Exception ex) {
            // Fail open: a database outage must degrade to at-least-once processing rather than
            // silently dropping every event.
            log.warn("Inbox lookup failed for event '{}' ({}); treating as not-yet-processed.",
                    eventId, ex.getMessage());
            return false;
        }
    }

    /**
     * Records the event as processed, durably and in the caller's transaction.
     * <p>
     * Must be called <b>after</b> the projection work succeeds and within the same transaction, so
     * the two commit together.
     * <p>
     * Uses a plain {@code save} rather than a native {@code INSERT ... ON CONFLICT DO NOTHING}.
     * That syntax is PostgreSQL-specific and is a syntax error on H2 (used by the test profile),
     * which made the insert throw and roll back the whole consuming transaction — so no event was
     * ever processed. The primary key still arbitrates a genuine concurrent duplicate: the losing
     * transaction fails and is retried, which is the correct at-least-once outcome.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void markProcessed(String eventId, String topic, String eventType,
                              String consumerGroup, Integer partitionId, Long offsetId) {
        if (eventId == null) {
            return;
        }
        if (!repository.existsByEventIdAndConsumerGroup(eventId, consumerGroup)) {
            repository.save(new ProcessedEventEntity(
                    eventId, topic, eventType, consumerGroup, partitionId, offsetId));
        }
        // Redis is a cache of the same fact; if it fails the database still holds the truth.
        redisGuard.markProcessed(eventId);
    }

    /** Retention cleanup, invoked by a scheduled job. */
    @Transactional
    public int purgeOlderThan(Instant cutoff) {
        return repository.deleteOlderThan(cutoff);
    }
}
