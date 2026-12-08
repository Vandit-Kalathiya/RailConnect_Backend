package com.railconnect.insight_service.event.replay;

/** Lifecycle of an operator-initiated replay. */
public enum ReplayStatus {
    /** Recorded but not yet started. */
    REQUESTED,
    /** In progress. */
    RUNNING,
    /** Every matched event was republished. */
    COMPLETED,
    /** Finished with at least one failure, or could not run at all. */
    FAILED
}
