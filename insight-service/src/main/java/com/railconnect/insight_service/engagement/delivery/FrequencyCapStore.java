package com.railconnect.insight_service.engagement.delivery;

import com.railconnect.insight_service.engagement.config.EngagementProperties;
import com.railconnect.insight_service.engagement.trigger.Severity;
import com.railconnect.insight_service.engagement.trigger.TriggerType;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Distributed-safe frequency capping (08, 29). Uses a single atomic Redis {@code INCR} as the
 * cap decision itself — never a separate GET-then-check-then-INCREMENT, which would race across
 * concurrent instances/threads.
 * <p>
 * <b>Time-sensitive categories are capped too.</b> The previous behaviour exempted them entirely
 * ({@code severity == TIME_SENSITIVE -> false}), which meant a disruption affecting a whole route
 * could send an unbounded number of urgent notifications — each individually justified, collectively
 * spam that trains passengers to ignore the urgent ones. Urgent messages now have their own
 * <em>separate, higher</em> quota rather than no quota, so a genuine critical alert still gets
 * through while a flood is bounded.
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
     * when the result is "capped") so the decision remains correct under concurrent callers —
     * there is no separate un-increment path, by design (29).
     */
    public boolean incrementAndCheckExceedsCap(String userId, TriggerType category, Severity severity) {
        int cap = capFor(severity);
        Duration window = windowFor(severity);
        String key = KEY_PREFIX + userId + ":" + category;

        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, window);
        }
        return count != null && count > cap;
    }

    /**
     * The cap for a severity.
     * <p>
     * {@code TIME_SENSITIVE} has its own configured quota rather than {@code Integer.MAX_VALUE}.
     * An uncapped tier is not a policy — it is the absence of one, and it makes the urgent path the
     * one an attacker or a bug can use to send without limit.
     */
    private int capFor(Severity severity) {
        return switch (severity) {
            case TIME_SENSITIVE -> properties.getDelivery().getUrgentCapPerCategoryPerDay();
            case STANDARD -> properties.getDelivery().getStandardCapPerCategoryPerDay();
            case LOW_URGENCY -> properties.getDelivery().getLowUrgencyCapPerWeek();
        };
    }

    /**
     * The window for a severity.
     * <p>
     * {@code TIME_SENSITIVE} previously used {@link Duration#ZERO}, which expired the counter
     * immediately — so the cap could never trigger even if a cap had been set. Urgent now uses a real
     * window.
     */
    private Duration windowFor(Severity severity) {
        return switch (severity) {
            case TIME_SENSITIVE -> Duration.ofDays(1);
            case STANDARD -> Duration.ofDays(1);
            case LOW_URGENCY -> Duration.ofDays(7);
        };
    }

    /** The deduplication window for an urgent notification, used to suppress repeats of one incident. */
    public Duration urgentDedupeWindow() {
        return properties.getDelivery().getUrgentDedupeWindow();
    }
}
