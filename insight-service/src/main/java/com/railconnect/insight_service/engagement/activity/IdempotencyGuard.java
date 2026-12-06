package com.railconnect.insight_service.engagement.activity;

import com.railconnect.insight_service.engagement.config.EngagementProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Application-level idempotency for at-least-once Kafka delivery (35/36). Backed by Redis, retained
 * long enough to absorb any realistic redelivery/retry window — not relied on as the sole
 * correctness mechanism further downstream (the frequency cap and duplicate-recommendation checks in
 * {@code delivery/} provide a second, independent line of defence).
 * <p>
 * Two distinct operations, deliberately separated:
 * <ul>
 *   <li>{@link #isAlreadyProcessed} — a read used to skip redelivery of work that <em>succeeded</em>.</li>
 *   <li>{@link #markProcessed} — a write performed only <em>after</em> processing succeeds.</li>
 * </ul>
 * A single atomic "claim before processing" operation was the previous design and was wrong: when
 * processing then failed, the event stayed marked as done, so the retry was skipped and the event
 * was lost. Recording completion rather than intent means a failed event is retried and, if it keeps
 * failing, reaches the DLQ instead of vanishing.
 * <p>
 * {@link #claimForProcessing} is retained for callers that need to prevent concurrent processing of
 * the same event; it uses an atomic {@code SET ... NX} so there is never a check-then-act race.
 */
@Component
public class IdempotencyGuard {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyGuard.class);

    private static final String KEY_PREFIX = "processed-event:";
    private static final String CLAIM_PREFIX = "processing-event:";

    private final StringRedisTemplate redisTemplate;
    private final EngagementProperties properties;

    public IdempotencyGuard(StringRedisTemplate redisTemplate, EngagementProperties properties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    /**
     * @return true when this event has already been processed successfully.
     *         Fails open (returns false) if Redis is unavailable, so a Redis outage degrades to
     *         at-least-once processing rather than dropping every event.
     */
    public boolean isAlreadyProcessed(String eventId) {
        if (eventId == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(KEY_PREFIX + eventId));
        } catch (Exception ex) {
            log.warn("Idempotency check failed for event '{}' ({}); treating as not-yet-processed.",
                    eventId, ex.getMessage());
            return false;
        }
    }

    /**
     * Records that {@code eventId} was processed successfully. Must be called only after the work
     * has actually completed, never before.
     */
    public void markProcessed(String eventId) {
        if (eventId == null) {
            return;
        }
        try {
            redisTemplate.opsForValue()
                    .set(KEY_PREFIX + eventId, "1", properties.getDelivery().getIdempotencyRetention());
        } catch (Exception ex) {
            // A failed mark means possible duplicate processing later, which is the safe direction
            // for an at-least-once pipeline; it must not fail the event that already succeeded.
            log.warn("Could not record event '{}' as processed ({}); it may be reprocessed.",
                    eventId, ex.getMessage());
        }
    }

    /**
     * Atomically claims {@code eventId} for processing.
     *
     * @return {@code true} if this caller won the claim and should process the event;
     *         {@code false} if it was already claimed or processed.
     */
    public boolean claimForProcessing(String eventId) {
        if (eventId == null) {
            return true;
        }
        try {
            Boolean firstTime = redisTemplate.opsForValue()
                    .setIfAbsent(CLAIM_PREFIX + eventId, "1",
                            properties.getDelivery().getIdempotencyRetention());
            return Boolean.TRUE.equals(firstTime);
        } catch (Exception ex) {
            log.warn("Idempotency claim failed for event '{}' ({}); proceeding without the claim.",
                    eventId, ex.getMessage());
            return true;
        }
    }

    /**
     * Atomically marks {@code eventId} as processed.
     *
     * @return {@code true} if it was NOT already processed.
     * @deprecated Prefer {@link #isAlreadyProcessed} plus {@link #markProcessed}. Marking before
     *             processing loses the event when processing fails.
     */
    @Deprecated(since = "T10", forRemoval = true)
    public boolean markIfNotProcessed(String eventId) {
        if (eventId == null) {
            return true;
        }
        Boolean firstTime = redisTemplate.opsForValue()
                .setIfAbsent(KEY_PREFIX + eventId, "1", properties.getDelivery().getIdempotencyRetention());
        return Boolean.TRUE.equals(firstTime);
    }
}
