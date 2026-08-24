package com.railconnect.insight_service.engagement.trigger;

import com.railconnect.insight_service.engagement.activity.ActivityEvent;
import com.railconnect.insight_service.engagement.aggregation.UserActivityContext;
import com.railconnect.insight_service.engagement.config.EngagementProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DelayImpactTriggerTest {

    private DelayImpactTrigger trigger;

    @BeforeEach
    void setUp() {
        EngagementProperties properties = new EngagementProperties();
        properties.getTriggers().setDelayThresholdMinutes(20);
        trigger = new DelayImpactTrigger(properties);
    }

    private ActivityEvent delayEvent(int delayMinutes, String trainNumber) {
        return new ActivityEvent("evt-1", "TrainDelayed", "1.0", Instant.now(), null, null, null,
                "Train", trainNumber, "simulation-service", Map.of("delayMinutes", delayMinutes));
    }

    @Test
    void doesNotMatch_belowThreshold() {
        UserActivityContext context = new UserActivityContext("user-1", Set.of(), Set.of("12951"));
        assertFalse(trigger.matches(delayEvent(19, "12951"), context));
    }

    @Test
    void matches_atThreshold_whenUserHasActiveBooking() {
        UserActivityContext context = new UserActivityContext("user-1", Set.of(), Set.of("12951"));
        assertTrue(trigger.matches(delayEvent(20, "12951"), context));
    }

    @Test
    void matches_aboveThreshold_whenUserHasActiveBooking() {
        UserActivityContext context = new UserActivityContext("user-1", Set.of(), Set.of("12951"));
        assertTrue(trigger.matches(delayEvent(21, "12951"), context));
    }

    @Test
    void doesNotMatch_whenUserHasNoActiveBookingOnThatTrain() {
        UserActivityContext context = new UserActivityContext("user-1", Set.of(), Set.of("99999"));
        assertFalse(trigger.matches(delayEvent(30, "12951"), context));
    }

    @Test
    void doesNotMatch_wrongEventType() {
        ActivityEvent other = new ActivityEvent("evt-2", "BookingCreated", "1.0", Instant.now(), null, "user-1", null,
                "Booking", "pnr-1", "booking-service", Map.of());
        UserActivityContext context = new UserActivityContext("user-1", Set.of(), Set.of("12951"));
        assertFalse(trigger.matches(other, context));
    }

    @Test
    void matchesIsIdempotent() {
        UserActivityContext context = new UserActivityContext("user-1", Set.of(), Set.of("12951"));
        ActivityEvent event = delayEvent(25, "12951");
        assertTrue(trigger.matches(event, context));
        assertTrue(trigger.matches(event, context));
    }

    @Test
    void buildMatch_carriesContext() {
        UserActivityContext context = new UserActivityContext("user-1", Set.of(), Set.of("12951"));
        TriggerMatch match = trigger.buildMatch(delayEvent(25, "12951"), context);
        assertTrue(match.context().containsKey("trainNumber"));
        assertTrue(match.context().containsKey("delayMinutes"));
        assertTrue(match.severity() == Severity.TIME_SENSITIVE);
    }
}
