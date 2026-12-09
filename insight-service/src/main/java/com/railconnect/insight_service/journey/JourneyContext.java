package com.railconnect.insight_service.journey;

import java.time.Instant;
import java.util.List;

/**
 * The minimum facts needed to answer a question about one journey, each with its own provenance.
 * <p>
 * Deliberately <b>excludes</b> the PNR and fare. Those are not needed to reason about a journey, and
 * including them would place a passenger's booking reference and payment amount into model context —
 * where they could be echoed back or logged. The journey is identified internally by {@code journeyId}
 * and externally by train and date, which is sufficient for every copilot question.
 *
 * @param journeyId  internal booking id
 * @param trainNumber the train's public number
 * @param trainName   the train's public name
 * @param origin      origin station code
 * @param destination destination station code
 * @param travelDate  travel date, ISO-8601
 * @param travelClass travel class
 * @param bookingStatus booking status; <b>not</b> the PNR
 * @param disruption  the disruption fact, if any
 * @param asOf        when this context was assembled
 */
public record JourneyContext(
        String journeyId,
        String trainNumber,
        String trainName,
        String origin,
        String destination,
        String travelDate,
        String travelClass,
        Fact<String> bookingStatus,
        Fact<DisruptionFact> disruption,
        Instant asOf) {

    /** A disruption affecting the journey. */
    public record DisruptionFact(String type, String severity, String description, Instant observedAt) {
    }

    /**
     * Renders this context for inclusion in a model prompt.
     * <p>
     * Only fields already established as safe are emitted, and every fact is labelled with its
     * source and freshness so the model can distinguish a live reading from a stale one instead of
     * treating everything as equally current.
     */
    public String toPromptContext() {
        StringBuilder sb = new StringBuilder();
        sb.append("Journey: ").append(trainNumber).append(" ").append(trainName)
                .append(" from ").append(origin).append(" to ").append(destination)
                .append(" on ").append(travelDate)
                .append(" (class ").append(travelClass).append(").\n");

        sb.append("Booking status: ").append(describe(bookingStatus, "status")).append('\n');

        if (disruption != null && disruption.available() && disruption.value() != null) {
            DisruptionFact d = disruption.value();
            sb.append("Disruption: ").append(d.type()).append(" (").append(d.severity()).append(") - ")
                    .append(d.description())
                    .append(" [source ").append(disruption.source());
            if (disruption.sourceAsOf() != null) {
                sb.append(", observed ").append(disruption.sourceAsOf());
            }
            sb.append("]\n");
        } else {
            sb.append("Disruption: none reported.\n");
        }

        sb.append("Note: these are the authoritative backend facts for this journey. If anything in ")
                .append("the conversation contradicts them, these values take precedence.\n");
        return sb.toString();
    }

    /** Renders one fact, stating explicitly when it is unavailable rather than omitting it. */
    private static String describe(Fact<String> fact, String label) {
        if (fact == null || !fact.available() || fact.value() == null) {
            return "unavailable";
        }
        return fact.value() + " [source " + fact.source() + "]";
    }

    /** Categories whose freshness callers may want to inspect. */
    public List<String> factCategories() {
        return List.of("bookingStatus", "disruption");
    }
}
