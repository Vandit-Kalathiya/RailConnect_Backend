package com.railconnect.insight_service.engagement.delivery;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.insight_service.engagement.config.EngagementProperties;
import com.railconnect.insight_service.engagement.trigger.TriggerType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Read-only client for User Service's notification preferences (26) - never duplicated as a
 * second authoritative store. On failure this fails CLOSED (14, 46): {@link #preferencesFor}
 * returns empty rather than a permissive default, except that a short-TTL Redis cache of the
 * last-known-good preferences is kept specifically so {@code TIME_SENSITIVE} categories (which
 * policy exempts from opt-out, per 14) can still be delivered using recent, real data rather
 * than an invented default.
 * <p>
 * <b>Documented assumption:</b> the exact preferences endpoint shape on {@code user-service} was
 * not verified in this pass (out of scope to audit that service here) - this client assumes a
 * {@code GET /api/v1/users/{userId}/preferences} contract wrapped in the platform's standard
 * {@code ApiResponse} envelope and degrades gracefully if that assumption is wrong.
 */
@Component
public class UserServiceClient {

    private static final Logger log = LoggerFactory.getLogger(UserServiceClient.class);
    private static final String CACHE_KEY_PREFIX = "engagement:user-prefs-cache:";
    private static final Duration CACHE_TTL = Duration.ofHours(6);

    private final RestClient restClient;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    private record RemoteEnvelope<T>(boolean success, T data) {
    }

    private record RemotePreferences(boolean recommendationsEnabled, Set<String> optedOutCategories,
                                      String preferredChannel, boolean pushEnabled, boolean emailEnabled, boolean smsEnabled) {
    }

    public UserServiceClient(EngagementProperties properties, StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.restClient = RestClient.builder().baseUrl(properties.getClients().getUserServiceUrl()).build();
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public Optional<NotificationPreferences> preferencesFor(String userId) {
        if (userId == null) {
            return Optional.empty();
        }
        try {
            RemoteEnvelope<RemotePreferences> envelope = restClient.get()
                    .uri("/api/v1/users/{userId}/preferences", userId)
                    .retrieve()
                    .body(new ParameterizedTypeReference<RemoteEnvelope<RemotePreferences>>() {
                    });
            if (envelope == null || !envelope.success() || envelope.data() == null) {
                return Optional.empty();
            }
            NotificationPreferences prefs = toDomain(envelope.data());
            cache(userId, prefs);
            return Optional.of(prefs);
        } catch (Exception ex) {
            log.warn("User Service preference lookup failed for '{}' - failing closed (14, 46): {}", userId, ex.getMessage());
            return Optional.empty();
        }
    }

    /** Last-known-good preferences, used only for the documented TIME_SENSITIVE opt-out exemption when User Service is down. */
    public Optional<NotificationPreferences> cachedPreferencesFor(String userId) {
        try {
            String json = redisTemplate.opsForValue().get(CACHE_KEY_PREFIX + userId);
            return json != null ? Optional.of(objectMapper.readValue(json, NotificationPreferences.class)) : Optional.empty();
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private void cache(String userId, NotificationPreferences prefs) {
        try {
            redisTemplate.opsForValue().set(CACHE_KEY_PREFIX + userId, objectMapper.writeValueAsString(prefs), CACHE_TTL);
        } catch (Exception ignored) {
            // best-effort cache write only
        }
    }

    private NotificationPreferences toDomain(RemotePreferences remote) {
        Set<TriggerType> optedOut = new HashSet<>();
        for (String category : remote.optedOutCategories()) {
            try {
                optedOut.add(TriggerType.valueOf(category));
            } catch (IllegalArgumentException ignored) {
                // unknown category name from User Service - ignore rather than fail the whole lookup
            }
        }
        Channel preferred = parseChannel(remote.preferredChannel());
        return new NotificationPreferences(remote.recommendationsEnabled(), optedOut, preferred,
                remote.pushEnabled(), remote.emailEnabled(), remote.smsEnabled());
    }

    private static Channel parseChannel(String value) {
        try {
            return value != null ? Channel.valueOf(value) : Channel.IN_APP;
        } catch (IllegalArgumentException ex) {
            return Channel.IN_APP;
        }
    }
}
