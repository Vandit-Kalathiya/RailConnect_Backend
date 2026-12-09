package com.railconnect.insight_service.engagement.delivery;

import com.railconnect.insight_service.engagement.config.EngagementProperties;
import com.railconnect.insight_service.engagement.trigger.Severity;
import com.railconnect.insight_service.engagement.trigger.TriggerType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies frequency capping, including for time-sensitive categories.
 * <p>
 * The regression under test: {@code TIME_SENSITIVE} was exempt from capping entirely, so a route-wide
 * disruption could send an unbounded number of urgent notifications. Each is individually justified;
 * together they train passengers to ignore the urgent channel, which defeats its purpose.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Frequency capping")
class FrequencyCapStoreTest {

    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    private EngagementProperties properties;
    private FrequencyCapStore store;
    /** Per-key counters, mirroring how Redis scopes INCR to a key. */
    private final java.util.Map<String, AtomicLong> counters = new java.util.concurrent.ConcurrentHashMap<>();

    @BeforeEach
    void setUp() {
        properties = new EngagementProperties();
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        // Redis increments the counter for the given key, so the mock must be per-key too: a single
        // shared counter would make every key look like the same bucket.
        when(valueOperations.increment(anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            return counters.computeIfAbsent(key, k -> new AtomicLong()).incrementAndGet();
        });
        lenient().when(redisTemplate.expire(anyString(), any(Duration.class))).thenReturn(true);
        counters.clear();
        store = new FrequencyCapStore(redisTemplate, properties);
    }

    @Test
    @DisplayName("a time-sensitive category is capped, not exempt")
    void timeSensitiveIsCapped() {
        int cap = properties.getDelivery().getUrgentCapPerCategoryPerDay();

        // The first `cap` messages are allowed.
        for (int i = 0; i < cap; i++) {
            assertFalse(store.incrementAndCheckExceedsCap("u1", TriggerType.DELAY_IMPACT, Severity.TIME_SENSITIVE),
                    "message " + (i + 1) + " of " + cap + " should be allowed");
        }
        // The next one exceeds: the flood is bounded.
        assertTrue(store.incrementAndCheckExceedsCap("u1", TriggerType.DELAY_IMPACT, Severity.TIME_SENSITIVE),
                "an uncapped urgent tier lets a route-wide disruption send without limit");
    }

    @Test
    @DisplayName("the urgent quota is more generous than the standard quota")
    void urgentQuotaExceedsStandardQuota() {
        // Urgent messages must still get through; the fix bounds them, it does not silence them.
        assertTrue(properties.getDelivery().getUrgentCapPerCategoryPerDay()
                        > properties.getDelivery().getStandardCapPerCategoryPerDay(),
                "a critical alert must not be squeezed into the standard quota");
    }

    @Test
    @DisplayName("the urgent counter has a real window, not zero")
    void urgentCounterHasARealWindow() {
        store.incrementAndCheckExceedsCap("u1", TriggerType.DELAY_IMPACT, Severity.TIME_SENSITIVE);

        // A zero window would expire the counter immediately, so the cap could never trigger even if
        // one had been configured.
        verify(redisTemplate).expire(anyString(), org.mockito.ArgumentMatchers.eq(Duration.ofDays(1)));
    }

    @Test
    @DisplayName("the cap is applied per user and per category")
    void capIsScopedPerUserAndCategory() {
        int cap = properties.getDelivery().getUrgentCapPerCategoryPerDay();
        for (int i = 0; i < cap; i++) {
            store.incrementAndCheckExceedsCap("u1", TriggerType.DELAY_IMPACT, Severity.TIME_SENSITIVE);
        }

        // A different user is unaffected.
        assertFalse(store.incrementAndCheckExceedsCap("u2", TriggerType.DELAY_IMPACT, Severity.TIME_SENSITIVE));
        // As is a different category for the same user.
        assertFalse(store.incrementAndCheckExceedsCap("u1", TriggerType.WAITLIST_PROMOTION, Severity.TIME_SENSITIVE));
    }

    @Test
    @DisplayName("standard and low-urgency categories keep their own caps")
    void otherSeveritiesKeepTheirCaps() {
        int standard = properties.getDelivery().getStandardCapPerCategoryPerDay();
        for (int i = 0; i < standard; i++) {
            assertFalse(store.incrementAndCheckExceedsCap("u3", TriggerType.POST_JOURNEY_REVIEW, Severity.STANDARD));
        }
        assertTrue(store.incrementAndCheckExceedsCap("u3", TriggerType.POST_JOURNEY_REVIEW, Severity.STANDARD));
    }

    @Test
    @DisplayName("the urgent deduplication window is configured and distinct from the daily quota")
    void urgentDedupeWindowIsConfigured() {
        // The quota bounds how many urgent messages a user gets; the dedupe window bounds how often
        // they are told about the same incident as it evolves.
        assertTrue(properties.getDelivery().getUrgentDedupeWindow().toMinutes() > 0);
        assertTrue(store.urgentDedupeWindow().toMinutes() > 0);
    }

    @Test
    @DisplayName("every severity increments, so the decision stays correct under concurrency")
    void everySeverityIncrements() {
        store.incrementAndCheckExceedsCap("u4", TriggerType.DELAY_IMPACT, Severity.TIME_SENSITIVE);
        store.incrementAndCheckExceedsCap("u4", TriggerType.DELAY_IMPACT, Severity.STANDARD);

        // There is no un-increment path by design (29): a capped message still counts.
        verify(valueOperations, org.mockito.Mockito.times(2)).increment(anyString());
    }
}
