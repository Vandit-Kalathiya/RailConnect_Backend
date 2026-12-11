package com.railconnect.insight_service.accessibility;

/**
 * The outcome of evaluating one accessibility requirement (T24 / Notion Feature 14).
 * <p>
 * {@code UNKNOWN} is a first-class result and the reason this is not a boolean. A passenger who
 * needs step-free access must not be told a route is suitable because nobody recorded whether the
 * station has a lift — the absence of a finding is not a finding. {@code UNKNOWN} is treated as a
 * failure by the filter, so an unverified route is withheld rather than recommended.
 */
public enum AccessibilityOutcome {
    /** Every requirement is verified present. */
    PASS,
    /** A requirement is verified absent. */
    FAIL,
    /** A requirement could not be verified: no attribute recorded, or the record has expired. */
    UNKNOWN
}
