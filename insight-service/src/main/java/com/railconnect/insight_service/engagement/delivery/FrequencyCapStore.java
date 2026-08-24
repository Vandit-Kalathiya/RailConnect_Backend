package com.railconnect.insight_service.engagement.delivery;

import com.railconnect.insight_service.engagement.config.EngagementProperties;
import com.railconnect.insight_service.engagement.trigger.Severity;
import com.railconnect.insight_service.engagement.trigger.TriggerType;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Distributed-safe frequency capping (08, 29). Uses a single atomic Redis {@code INCR} as the
 * cap decision itself - never a separate GET-then-check-then-INCREMENT, which would race across
 * concurrent instances/threads. TIME_SENSITIVE categories are never capped (08's documented
 * default), matching the "operationally critical, always delivered" policy.
 */
@Component
public class FrequencyCapStore {

    private static final String KEY_PREFIX = "freq-cap:";

    private final StringRedisTemplate redisTemplate;
    private final EngagementProperties properties;

    public FrequencyCapStore(StringRedisTemplate redisTemplate, EngagementProperties properties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    /**
     * Atomically increments this user+category's counter and returns whether the resulting
     * count exceeds the configured cap for the category's severity. Always increments (even
     * when the result is "capped") so the decision remains correct under concurrent callers -
     * there is no separate un-increment path, by design (29).
     */
    public boolean incrementAndCheckExceedsCap(String userId, TriggerType category, Severity severity) {
        if (severity == Severity.TIME_SENSITIVE) {
            return false;
        }
        int cap = capFor(severity);
        Duration window = windowFor(severity);
        String key = KEY_PREFIX + userId + ":" + category;

        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, window);
        }
        return count != null && count > cap;
    }

    private int capFor(Severity severity) {
        return switch (severity) {
            case TIME_SENSITIVE -> Integer.MAX_VALUE;
            case STANDARD -> properties.getDelivery().getStandardCapPerCategoryPerDay();
            case LOW_URGENCY -> properties.getDelivery().getLowUrgencyCapPerWeek();
        };
    }

    private Duration windowFor(Severity severity) {
        return switch (severity) {
            case TIME_SENSITIVE -> Duration.ZERO;
            case STANDARD -> Duration.ofDays(1);
            case LOW_URGENCY -> Duration.ofDays(7);
        };
    }
}
