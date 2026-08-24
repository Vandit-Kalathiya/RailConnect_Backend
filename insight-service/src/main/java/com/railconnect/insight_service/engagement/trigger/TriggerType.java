package com.railconnect.insight_service.engagement.trigger;

/** Bounded set of trigger/recommendation categories (06, 71) - doubles as the frequency-cap category (08). */
public enum TriggerType {
    DELAY_IMPACT,
    WAITLIST_PROMOTION,
    ABANDONED_SEAT_HOLD,
    POST_CANCELLATION_REBOOK,
    POST_JOURNEY_REVIEW
}
