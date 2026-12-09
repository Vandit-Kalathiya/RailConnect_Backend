package com.railconnect.insight_service.station;

import java.time.Instant;

/**
 * A live station or platform alert.
 *
 * @param type      bounded alert kind
 * @param message   human-readable description
 * @param severity  bounded severity
 * @param source    the authoritative system that produced it
 * @param sourceAsOf when that system observed the condition — the reader's basis for judging
 *                   staleness, which is why it is separate from {@code retrievedAt}
 * @param retrievedAt when this service fetched it
 */
public record StationAlertDto(
        AlertType type,
        String message,
        AlertSeverity severity,
        String source,
        Instant sourceAsOf,
        Instant retrievedAt) {

    /** Bounded alert kinds, so a caller cannot invent one. */
    public enum AlertType {
        PLATFORM_CHANGE,
        DELAY,
        CANCELLATION,
        DIVERSION,
        MAINTENANCE,
        WEATHER,
        OTHER
    }

    /** Bounded severities. */
    public enum AlertSeverity {
        INFO,
        WARNING,
        CRITICAL
    }
}
