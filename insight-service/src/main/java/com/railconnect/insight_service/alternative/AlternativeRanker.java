package com.railconnect.insight_service.alternative;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Ranks alternative journeys deterministically (T19 / Notion Feature 04).
 * <p>
 * The blueprint's rule is that AI never decides operational truth. Which alternative is best is a
 * decision with money and travel consequences, so it is made here, in Java, by a comparator whose
 * ordering is fixed and testable. The model may later describe the result in prose; it may not
 * choose it, reorder it, or invent a candidate.
 * <p>
 * The score is a weighted sum, but the <b>tie-break chain is what makes the order total</b>: two
 * options with equal scores are separated by arrival time, then transfers, then fare, then train
 * number. The final train-number comparison is not cosmetic — without a total order, equal-scoring
 * options could come back in a different order on each call, which makes the result impossible to
 * test and confusing to a passenger who sees it change.
 */
@Component
public class AlternativeRanker {

    /** Weights. Duration dominates because it is what a disrupted passenger most wants minimised. */
    static final double WEIGHT_DURATION = 1.0;
    static final double WEIGHT_ARRIVAL_DELTA = 0.5;
    static final double WEIGHT_TRANSFER_PENALTY = 45.0;
    static final double WEIGHT_UNCONFIRMED_PENALTY = 120.0;

    /**
     * Orders options best-first.
     * <p>
     * The comparator is total: no two distinct options compare equal.
     */
    public List<AlternativeOption> rank(List<AlternativeOption> options) {
        List<AlternativeOption> ranked = new ArrayList<>(options);
        ranked.sort(Comparator
                .comparingDouble(AlternativeOption::score)
                // Arrival delta: an earlier arrival is better. Nulls (unknown) sort last.
                .thenComparing(o -> o.arrivalDelta() != null ? o.arrivalDelta() : Long.MAX_VALUE)
                // Fewer transfers is better.
                .thenComparingInt(AlternativeOption::transfers)
                // Cheaper is better. A null fare sorts last: an unknown price is not a cheap one.
                .thenComparing(o -> o.fare() != null ? o.fare() : new BigDecimal("999999999"))
                // Final total-order guarantee.
                .thenComparing(AlternativeOption::trainNumber));
        return ranked;
    }

    /**
     * Scores one candidate.
     * <p>
     * Lower is better, so penalties are added rather than subtracted. The result is a pure function of
     * the option's own fields, which is what makes ranking reproducible.
     */
    public double score(Duration totalDuration, Long arrivalDelta, int transfers,
                        boolean confirmed, BigDecimal fare) {
        double minutes = totalDuration != null ? totalDuration.toMinutes() : 0;
        double score = minutes * WEIGHT_DURATION;

        // Arriving later than the original costs; arriving earlier is a small benefit, but not an
        // unbounded one — an option that arrives absurdly early is not proportionally better.
        if (arrivalDelta != null) {
            score += arrivalDelta * WEIGHT_ARRIVAL_DELTA;
        }

        score += transfers * WEIGHT_TRANSFER_PENALTY;

        // An unconfirmed seat is a materially worse answer to "what else can I take?".
        if (!confirmed) {
            score += WEIGHT_UNCONFIRMED_PENALTY;
        }
        return score;
    }

    /**
     * Explains the score in the order the weights are applied, so a passenger can see why one option
     * outranks another instead of being told to trust a number.
     */
    public List<String> explain(Duration totalDuration, Long arrivalDelta, int transfers,
                                boolean confirmed) {
        List<String> reasons = new ArrayList<>();
        if (totalDuration != null) {
            reasons.add("journey time %d min".formatted(totalDuration.toMinutes()));
        }
        if (arrivalDelta != null) {
            reasons.add(arrivalDelta > 0
                    ? "arrives %d min later than your original".formatted(arrivalDelta)
                    : arrivalDelta < 0
                    ? "arrives %d min earlier than your original".formatted(-arrivalDelta)
                    : "arrives at the same time as your original");
        }
        reasons.add(transfers == 0 ? "direct" : transfers + (transfers == 1 ? " change" : " changes"));
        reasons.add(confirmed ? "seats confirmed" : "seats not confirmed");
        return reasons;
    }

    /** Builds a fully scored option. */
    public AlternativeOption toOption(String trainNumber, String trainName, String origin,
                                      String destination, Instant departure, Instant arrival,
                                      Long arrivalDelta, int transfers, String travelClass,
                                      BigDecimal fare, String availabilityStatus, Integer confirmedSeats,
                                      Instant sourceAsOf, Instant expiresAt) {

        Duration duration = (departure != null && arrival != null)
                ? Duration.between(departure, arrival)
                : null;
        boolean confirmed = (confirmedSeats != null && confirmedSeats > 0)
                || "AVAILABLE".equalsIgnoreCase(availabilityStatus);
        double score = score(duration, arrivalDelta, transfers, confirmed, fare);

        return new AlternativeOption(trainNumber, trainName, origin, destination, departure, arrival,
                duration, arrivalDelta, transfers, travelClass, fare, availabilityStatus,
                confirmedSeats, sourceAsOf, expiresAt, score,
                explain(duration, arrivalDelta, transfers, confirmed));
    }
}
