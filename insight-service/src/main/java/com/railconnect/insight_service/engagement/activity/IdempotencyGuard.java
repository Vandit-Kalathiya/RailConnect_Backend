package com.railconnect.insight_service.engagement.activity;

import com.railconnect.insight_service.engagement.config.EngagementProperties;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Application-level idempotency for at-least-once Kafka delivery (35/36). Backed by an atomic
 * Redis {@code SET ... NX} (never a check-then-act race), retained long enough to absorb any
 * realistic redelivery/retry window - not relied on as the sole correctness mechanism further
 * downstream (the frequency cap and duplicate-recommendation checks in {@code delivery/} provide
 * a second, independent line of defence).
 */
@Component
public class IdempotencyGuard {

    private static final String KEY_PREFIX = "processed-event:";

    private final StringRedisTemplate redisTemplate;
    private final EngagementProperties properties;

    public IdempotencyGuard(StringRedisTemplate redisTemplate, EngagementProperties properties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    /** Atomically marks {@code eventId} as processed; returns {@code true} if it was NOT already processed. */
    public boolean markIfNotProcessed(String eventId) {
        if (eventId == null) {
            return true;
        }
        Boolean firstTime = redisTemplate.opsForValue()
                .setIfAbsent(KEY_PREFIX + eventId, "1", properties.getDelivery().getIdempotencyRetention());
        return Boolean.TRUE.equals(firstTime);
    }
}
