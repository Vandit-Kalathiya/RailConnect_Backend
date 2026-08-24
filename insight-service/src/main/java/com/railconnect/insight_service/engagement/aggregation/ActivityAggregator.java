package com.railconnect.insight_service.engagement.aggregation;

import com.railconnect.insight_service.engagement.activity.ActivityEvent;
import com.railconnect.insight_service.engagement.config.EngagementProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.Set;

/**
 * Real-time, Redis-backed feature/session store (05) - the platform's lightweight equivalent of
 * a feature store. Never the system of record (long-term/durable state lives in PostgreSQL, 10);
 * if Redis is unavailable, callers degrade to single-event evaluation rather than failing (14).
 * <p>
 * <b>Join-key note (resolved ambiguity):</b> the documented {@code active-bookings:{userId}}
 * index is described as holding train identifiers, illustrated in 05/06 as "trainOperationId".
 * In this codebase, booking events (which are user-scoped) carry {@code trainNumber}, while the
 * simulation platform's delay/train-state events (which are NOT user-scoped) also carry
 * {@code trainNumber} - not simulation's internal {@code trainOperationId}, which booking never
 * sees. {@code trainNumber} is therefore the only identifier present on both sides and is used
 * as the join key throughout the engagement module (documented here rather than silently
 * assumed).
 * <p>
 * <b>Necessary extension beyond the documented pseudocode:</b> a delay event has no
 * {@code userId} (it isn't user-scoped) - to actually fan a {@code DelayImpactTrigger} match out
 * to every affected user (06's flagship scenario), the engine needs the *reverse* index (train
 * -&gt; affected users), which the documented {@code active-bookings:{userId}} key alone cannot
 * provide. {@code train-bookings:{trainNumber}} is maintained here for exactly that purpose -
 * see {@link com.railconnect.insight_service.engagement.trigger.RecommendationTriggerEngine}.
 */
@Component
public class ActivityAggregator {

    private static final Logger log = LoggerFactory.getLogger(ActivityAggregator.class);
    private static final String ACTIVITY_KEY_PREFIX = "activity:";
    private static final String ACTIVE_BOOKINGS_KEY_PREFIX = "active-bookings:";
    private static final String TRAIN_BOOKINGS_KEY_PREFIX = "train-bookings:";

    private final StringRedisTemplate redisTemplate;
    private final EngagementProperties properties;
    private final Clock clock;

    public ActivityAggregator(StringRedisTemplate redisTemplate, EngagementProperties properties, Clock clock) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
        this.clock = clock;
    }

    public void onActivityEvent(ActivityEvent event) {
        try {
            if (event.userId() != null) {
                Duration window = properties.getDelivery().getRollingActivityWindow();
                String activityKey = ACTIVITY_KEY_PREFIX + event.userId();
                redisTemplate.opsForZSet().add(activityKey, event.summarize(), event.occurredAt().toEpochMilli());
                redisTemplate.expire(activityKey, window);
                pruneOlderThan(activityKey, window);
            }

            String trainNumber = event.entityType() != null && event.entityType().equals("Train") ? event.entityId() : null;

            if ("BookingConfirmed".equals(event.eventType()) && event.userId() != null && trainNumber != null) {
                redisTemplate.opsForSet().add(ACTIVE_BOOKINGS_KEY_PREFIX + event.userId(), trainNumber);
                redisTemplate.opsForSet().add(TRAIN_BOOKINGS_KEY_PREFIX + trainNumber, event.userId());
            } else if (("BookingCancelled".equals(event.eventType()) || "BookingCompleted".equals(event.eventType()))
                    && event.userId() != null && trainNumber != null) {
                redisTemplate.opsForSet().remove(ACTIVE_BOOKINGS_KEY_PREFIX + event.userId(), trainNumber);
                redisTemplate.opsForSet().remove(TRAIN_BOOKINGS_KEY_PREFIX + trainNumber, event.userId());
            }
        } catch (Exception ex) {
            log.warn("Activity aggregation failed for event '{}' (degrading to no short-term context, 14): {}",
                    event.eventId(), ex.getMessage());
        }
    }

    public UserActivityContext contextFor(String userId) {
        if (userId == null) {
            return UserActivityContext.empty(null);
        }
        try {
            Set<String> recent = redisTemplate.opsForZSet().range(ACTIVITY_KEY_PREFIX + userId, 0, -1);
            Set<String> activeBookings = redisTemplate.opsForSet().members(ACTIVE_BOOKINGS_KEY_PREFIX + userId);
            return new UserActivityContext(userId, recent != null ? recent : Set.of(), activeBookings != null ? activeBookings : Set.of());
        } catch (Exception ex) {
            log.warn("Failed to load activity context for user '{}' (degrading to empty context, 14): {}", userId, ex.getMessage());
            return UserActivityContext.empty(userId);
        }
    }

    /** Reverse index: every user currently holding an active booking on this train (for fan-out delay matching). */
    public Set<String> usersBookedOnTrain(String trainNumber) {
        if (trainNumber == null) {
            return Set.of();
        }
        try {
            Set<String> members = redisTemplate.opsForSet().members(TRAIN_BOOKINGS_KEY_PREFIX + trainNumber);
            return members != null ? members : Set.of();
        } catch (Exception ex) {
            log.warn("Failed to load train-bookings index for '{}': {}", trainNumber, ex.getMessage());
            return Set.of();
        }
    }

    private void pruneOlderThan(String key, Duration window) {
        long cutoff = clock.instant().minus(window).toEpochMilli();
        redisTemplate.opsForZSet().removeRangeByScore(key, Double.NEGATIVE_INFINITY, cutoff);
    }
}
