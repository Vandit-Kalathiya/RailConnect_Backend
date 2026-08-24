package com.railconnect.insight_service.profile;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/**
 * Live, short-TTL behavioural profile per user, built entirely from consumed Kafka activity
 * events (never from a client request) - the "feature store" that lets
 * {@code RecommendationTriggerEngine} reason about what a user is doing right now
 * (last search, an in-progress seat hold, their most recent booking) without querying every
 * upstream service synchronously.
 * <p>
 * Backed by Redis so it survives individual {@code insight-service} instance restarts and is
 * shared across all instances (see {@link com.railconnect.insight_service.realtime.InsightRealtimeRelayPublisher}
 * for the equivalent pattern on the delivery side).
 */
@Service
public class UserActivityProfileService {

    private static final String PROFILE_KEY_PREFIX = "insight:profile:user:";
    private static final String HOLD_KEY_PREFIX = "insight:hold:";
    private static final String BOOKED_TRAIN_KEY_PREFIX = "insight:booked-trains:user:";
    private static final Duration PROFILE_TTL = Duration.ofHours(6);

    private final StringRedisTemplate redisTemplate;

    public UserActivityProfileService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /** Records the user's most recent search so a "you searched but didn't book" nudge is possible. */
    public void recordSearch(String userId, String origin, String destination) {
        if (userId == null) {
            return;
        }
        String key = PROFILE_KEY_PREFIX + userId;
        redisTemplate.opsForHash().putAll(key, Map.of(
                "lastSearchOrigin", nullToEmpty(origin),
                "lastSearchDestination", nullToEmpty(destination),
                "lastSearchAt", String.valueOf(System.currentTimeMillis())));
        redisTemplate.expire(key, PROFILE_TTL);
    }

    /** Tracks an in-progress seat hold so an abandoned-cart nudge can fire if it's never confirmed. */
    public void recordSeatHold(String holdReference, String userId, String trainId, Duration holdDuration) {
        if (holdReference == null) {
            return;
        }
        redisTemplate.opsForValue().set(HOLD_KEY_PREFIX + holdReference,
                (userId != null ? userId : "") + "|" + (trainId != null ? trainId : ""), holdDuration);
    }

    public void clearSeatHold(String holdReference) {
        if (holdReference != null) {
            redisTemplate.delete(HOLD_KEY_PREFIX + holdReference);
        }
    }

    public Optional<String[]> peekSeatHold(String holdReference) {
        if (holdReference == null) {
            return Optional.empty();
        }
        String value = redisTemplate.opsForValue().get(HOLD_KEY_PREFIX + holdReference);
        return Optional.ofNullable(value).map(v -> v.split("\\|", 2));
    }

    /** Associates a confirmed booking's train with the user, so live delay signals can be matched back to them. */
    public void recordBookedTrain(String userId, String trainId) {
        if (userId == null || trainId == null) {
            return;
        }
        String key = BOOKED_TRAIN_KEY_PREFIX + trainId;
        redisTemplate.opsForSet().add(key, userId);
        redisTemplate.expire(key, PROFILE_TTL);
    }

    public java.util.Set<String> usersBookedOnTrain(String trainId) {
        if (trainId == null) {
            return java.util.Set.of();
        }
        java.util.Set<String> members = redisTemplate.opsForSet().members(BOOKED_TRAIN_KEY_PREFIX + trainId);
        return members != null ? members : java.util.Set.of();
    }

    private static String nullToEmpty(String value) {
        return value != null ? value : "";
    }
}
