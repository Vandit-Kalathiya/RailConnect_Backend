package com.railconnect.insight_service.engagement.trigger;

import com.railconnect.insight_service.engagement.activity.ActivityEvent;
import com.railconnect.insight_service.engagement.aggregation.UserActivityContext;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaitlistPromotionTriggerTest {

    private final WaitlistPromotionTrigger trigger = new WaitlistPromotionTrigger();

    @Test
    void matches_racPromoted() {
        ActivityEvent event = new ActivityEvent("e1", "RACPromoted", "1.0", Instant.now(), null, "user-1", null,
                "SeatHold", "wl-1", "train-catalog-service", Map.of());
        assertTrue(trigger.matches(event, new UserActivityContext("user-1", Set.of(), Set.of())));
    }

    @Test
    void matches_waitlistPromoted() {
        ActivityEvent event = new ActivityEvent("e2", "WaitlistPromoted", "1.0", Instant.now(), null, "user-1", null,
                "SeatHold", "wl-2", "train-catalog-service", Map.of());
        assertTrue(trigger.matches(event, new UserActivityContext("user-1", Set.of(), Set.of())));
    }

    @Test
    void doesNotMatch_unrelatedEvent() {
        ActivityEvent event = new ActivityEvent("e3", "SeatHeld", "1.0", Instant.now(), null, "user-1", null,
                "SeatHold", "wl-3", "train-catalog-service", Map.of());
        assertFalse(trigger.matches(event, new UserActivityContext("user-1", Set.of(), Set.of())));
    }

    @Test
    void doesNotMatch_withoutUser() {
        ActivityEvent event = new ActivityEvent("e4", "RACPromoted", "1.0", Instant.now(), null, null, null,
                "SeatHold", "wl-4", "train-catalog-service", Map.of());
        assertFalse(trigger.matches(event, UserActivityContext.empty(null)));
    }
}
