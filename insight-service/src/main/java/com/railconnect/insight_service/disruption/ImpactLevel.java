package com.railconnect.insight_service.disruption;

/**
 * Whether a booking is affected by a disruption.
 * <p>
 * {@code UNKNOWN} exists so an unassessable booking is never silently treated as unaffected. Telling
 * a passenger nothing when the system could not decide is different from telling them they are fine.
 */
public enum ImpactLevel {
    IMPACTED,
    NOT_IMPACTED,
    UNKNOWN
}
