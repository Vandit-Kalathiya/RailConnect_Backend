package com.railconnect.insight_service.engagement.trigger;

import com.railconnect.insight_service.engagement.activity.ActivityEvent;
import com.railconnect.insight_service.engagement.aggregation.UserActivityContext;
import com.railconnect.insight_service.engagement.config.EngagementProperties;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbandonedSeatHoldTriggerTest {

    private final Instant now = Instant.parse("2026-01-01T00:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final EngagementProperties properties = new EngagementProperties();
    private final AbandonedSeatHoldTrigger trigger = new AbandonedSeatHoldTrigger(properties, clock);

    private ActivityEvent seatReleased(String status, Instant occurredAt) {
        return new ActivityEvent("e1", "SeatReleased", "1.0", occurredAt, null, "user-1", null,
                "SeatHold", "hold-1", "train-catalog-service", status != null ? Map.of("status", status) : Map.of());
    }

    @Test
    void matches_whenExpired_withinWindow() {
        assertTrue(trigger.matches(seatReleased("EXPIRED", now.minus(Duration.ofMinutes(30))),
                new UserActivityContext("user-1", Set.of(), Set.of())));
    }

    @Test
    void doesNotMatch_whenDeliberatelyCancelled() {
        assertFalse(trigger.matches(seatReleased("USER_RELEASED", now.minus(Duration.ofMinutes(30))),
                new UserActivityContext("user-1", Set.of(), Set.of())));
    }

    @Test
    void doesNotMatch_whenReasonFieldMissing_conservativeDefault() {
        assertFalse(trigger.matches(seatReleased(null, now.minus(Duration.ofMinutes(30))),
                new UserActivityContext("user-1", Set.of(), Set.of())));
    }

    @Test
    void doesNotMatch_outsideReengagementWindow() {
        properties.getTriggers().setAbandonedHoldReengagementWindow(Duration.ofHours(2));
        assertFalse(trigger.matches(seatReleased("EXPIRED", now.minus(Duration.ofHours(3))),
                new UserActivityContext("user-1", Set.of(), Set.of())));
    }

    @Test
    void doesNotMatch_withoutUser() {
        ActivityEvent event = new ActivityEvent("e1", "SeatReleased", "1.0", now, null, null, null,
                "SeatHold", "hold-1", "train-catalog-service", Map.of("status", "EXPIRED"));
        assertFalse(trigger.matches(event, UserActivityContext.empty(null)));
    }
}
