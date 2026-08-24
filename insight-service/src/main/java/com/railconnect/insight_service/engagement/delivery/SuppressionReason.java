package com.railconnect.insight_service.engagement.delivery;

/** Every suppression is logged with exactly one of these - never silent (08, 30). */
public enum SuppressionReason {
    OPTED_OUT,
    FREQUENCY_CAPPED,
    DUPLICATE,
    EXPIRED,
    LOW_RELEVANCE,
    INVALID_CONTEXT,
    USER_SERVICE_UNAVAILABLE
}
