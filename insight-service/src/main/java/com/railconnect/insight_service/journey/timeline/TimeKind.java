package com.railconnect.insight_service.journey.timeline;

/**
 * Whether a timeline time is scheduled, actually observed, or estimated.
 * <p>
 * The blueprint's rule is that an estimate is never presented as an actual. Carrying the kind with
 * each item is what lets a renderer label an estimate honestly instead of showing every time as
 * equally certain.
 */
public enum TimeKind {
    /** From the timetable. */
    SCHEDULED,
    /** Observed by an authoritative system. */
    ACTUAL,
    /** Predicted; must be labelled as such. */
    ESTIMATED
}
