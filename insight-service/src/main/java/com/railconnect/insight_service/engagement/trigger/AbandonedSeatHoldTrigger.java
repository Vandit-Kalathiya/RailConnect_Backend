package com.railconnect.insight_service.engagement.trigger;

import com.railconnect.insight_service.engagement.activity.ActivityEvent;
import com.railconnect.insight_service.engagement.aggregation.UserActivityContext;
import com.railconnect.insight_service.engagement.config.EngagementProperties;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Set;

/**
 * Fires on {@code SeatReleased} when the release reason is hold expiry, not a deliberate
 * cancellation (06).
 * <p>
 * <b>Resolved ambiguity:</b> the exact field name/values train-catalog-service uses to
 * distinguish "hold expired naturally" from "released deliberately" was not confirmed against
 * its actual entity payload in this pass. This trigger looks for a {@code status}/{@code releaseReason}
 * field equal to one of {@code EXPIRED}/{@code TIMEOUT} (case-insensitive) and deliberately does
 * NOT match when that field is absent - the safer failure mode for a re-engagement nudge is a
 * missed trigger, not a false one sent to a user who cancelled on purpose.
 */
@Component
public class AbandonedSeatHoldTrigger implements RecommendationTrigger {

    private static final Set<String> EXPIRY_REASON_VALUES = Set.of("EXPIRED", "TIMEOUT", "HOLD_EXPIRED");

    private final EngagementProperties properties;
    private final Clock clock;

    public AbandonedSeatHoldTrigger(EngagementProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public boolean matches(ActivityEvent event, UserActivityContext context) {
        if (!"SeatReleased".equals(event.eventType()) || context.userId() == null) {
            return false;
        }
        String reason = firstNonNullUpper(event.payloadString("status"), event.payloadString("releaseReason"));
        if (reason == null || !EXPIRY_REASON_VALUES.contains(reason)) {
            return false;
        }
        Duration window = properties.getTriggers().getAbandonedHoldReengagementWindow();
        return !Duration.between(event.occurredAt(), clock.instant()).minus(window).isPositive();
    }

    @Override
    public TriggerMatch buildMatch(ActivityEvent event, UserActivityContext context) {
        return TriggerMatch.of(TriggerType.ABANDONED_SEAT_HOLD, priority(), event.eventId(), context.userId(), event.occurredAt(),
                Map.of("holdReference", String.valueOf(event.entityId())));
    }

    @Override
    public TriggerType type() {
        return TriggerType.ABANDONED_SEAT_HOLD;
    }

    @Override
    public Severity priority() {
        return Severity.STANDARD;
    }

    private static String firstNonNullUpper(String... values) {
        for (String value : values) {
            if (value != null) {
                return value.toUpperCase();
            }
        }
        return null;
    }
}
