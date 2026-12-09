package com.railconnect.insight_service.journey.timeline;

/**
 * Milestones on a journey timeline.
 * <p>
 * A bounded vocabulary, so a producer cannot invent a milestone that no renderer understands. The
 * declared order is the display order, which keeps the timeline deterministic regardless of the
 * order events arrive in.
 */
public enum TimelineMilestone {
    BOOKING_CONFIRMED,
    TICKET_ISSUED,
    CHECK_IN_OPEN,
    DEPARTURE_REMINDER,
    ARRIVED_AT_STATION,
    BOARDING_STARTED,
    DEPARTED,
    EN_ROUTE,
    DELAY_REPORTED,
    PLATFORM_CHANGED,
    ARRIVAL_REMINDER,
    ARRIVED,
    JOURNEY_COMPLETED,
    CANCELLED
}
