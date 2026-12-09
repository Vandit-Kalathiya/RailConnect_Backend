package com.railconnect.insight_service.disruption;

/**
 * Lifecycle of a disruption case.
 * <p>
 * {@code UNKNOWN} is a real state, not an error: a signal that arrived without enough detail to
 * assess is recorded as unknown rather than being guessed at or discarded. Silently dropping it
 * would mean a disruption the system saw has no record.
 */
public enum DisruptionStatus {
    /** Confirmed and currently affecting passengers. */
    OPEN,
    /** Observed but not yet severe enough to act on; kept under watch. */
    MONITORING,
    /** No longer in effect. */
    RESOLVED,
    /** Recorded, but the signal did not carry enough detail to assess. */
    UNKNOWN
}
