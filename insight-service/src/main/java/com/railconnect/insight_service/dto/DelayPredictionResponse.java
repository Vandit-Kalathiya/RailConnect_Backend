package com.railconnect.insight_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Delay forecast for a train.
 * <p>
 * Provenance fields ({@code method}, {@code status}, {@code source}, {@code asOf}, {@code freshness})
 * exist so a caller can tell a real observation from an estimate, and from "we do not know".
 * A delay figure must never be presented without that context: the previous implementation
 * invented fixed 5/20-minute values when telemetry was missing, which is indistinguishable
 * from a real reading once serialized.
 * <p>
 * The original six fields keep their names and positions, so existing consumers that read
 * {@code estimatedDelayMinutes}, {@code delayRisk}, etc. continue to work unchanged.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DelayPredictionResponse {

    private String trainNumber;
    private String origin;
    private String destination;

    /**
     * Forecast delay in minutes. Only meaningful when {@code status} is {@code AVAILABLE};
     * when the status is {@code INSUFFICIENT_DATA} this is 0 and must not be shown as a delay.
     */
    private int estimatedDelayMinutes;

    private String delayRisk; // "LOW", "MEDIUM", "HIGH", "CRITICAL", or "UNKNOWN"
    private double onTimeProbability;
    private String explanation;

    /** How the figure was produced: {@code LIVE_SIGNAL}, {@code MODEL_ASSISTED} or {@code UNAVAILABLE}. */
    private String method;

    /** Whether the figure can be trusted: {@code AVAILABLE} or {@code INSUFFICIENT_DATA}. */
    private String status;

    /** Where the underlying observation came from, or {@code null} when there is none. */
    private String source;

    /** When the underlying observation was made, or {@code null} when there is none. */
    private Instant asOf;

    /** Age of the observation in seconds at response time, or {@code null} when there is none. */
    private Long freshness;

    /** Convenience flag so callers do not have to string-match {@code status}. */
    private boolean advisoryOnly;

    /**
     * Backward-compatible constructor matching the original six-field shape.
     * Provenance defaults to "unknown provenance" rather than implying a live reading.
     */
    public DelayPredictionResponse(String trainNumber, String origin, String destination,
                                   int estimatedDelayMinutes, String delayRisk,
                                   double onTimeProbability, String explanation) {
        this(trainNumber, origin, destination, estimatedDelayMinutes, delayRisk, onTimeProbability, explanation,
                "UNAVAILABLE", "INSUFFICIENT_DATA", null, null, null, true);
    }
}
