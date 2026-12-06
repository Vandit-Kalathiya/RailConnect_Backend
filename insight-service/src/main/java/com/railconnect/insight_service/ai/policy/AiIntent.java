package com.railconnect.insight_service.ai.policy;

/**
 * Coarse intent categories for a concierge turn.
 * <p>
 * Intent decides which tools may be attached to the model call. Attaching every tool to every
 * turn (the previous behaviour) means a policy question can reach booking tools, which is both a
 * privacy surface and an unnecessary capability grant. The set is deliberately small and
 * deterministic: classification never depends on the model.
 */
public enum AiIntent {

    /** Looking up schedules/services between stations. */
    TRAIN_SEARCH,

    /** Running status, delay or live position of a specific train. */
    TRAIN_STATUS,

    /** Station facilities, codes, zones. */
    STATION_INFO,

    /** PNR or booking state — private data, requires ownership. */
    BOOKING_PNR,

    /** Policy, refund, baggage, FAQ content served from curated knowledge. */
    RAILWAY_POLICY,

    /** Anything not recognised; receives no tools at all. */
    OUT_OF_SCOPE
}
