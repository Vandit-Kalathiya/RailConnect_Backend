package com.railconnect.insight_service.station;

/**
 * Trust state of a reported fact.
 * <p>
 * {@code UNKNOWN} and {@code STALE} are first-class outcomes, not error cases. A passenger asking
 * whether a station has a lift needs to distinguish "yes", "no", and "we do not know"; collapsing
 * the last into either of the others is the failure mode this enum exists to prevent.
 */
public enum FactStatus {
    /** Backed by a current, in-window source. */
    AVAILABLE,
    /** The source asserts the facility is genuinely not present. */
    UNAVAILABLE,
    /** No registry entry exists for this category at this station. */
    UNKNOWN,
    /** An entry exists but its validity window has passed. */
    STALE
}
