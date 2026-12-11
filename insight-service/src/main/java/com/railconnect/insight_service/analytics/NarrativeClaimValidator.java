package com.railconnect.insight_service.analytics;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Validates an AI-generated operational narrative against the snapshot it was given
 * (T25 / Notion Feature 15).
 * <p>
 * The failure this prevents: a model asked to "review these KPIs and write an executive summary" can
 * produce a fluent, confident paragraph containing a number that appears nowhere in the data. Loose
 * prose is hard to check, but a figure is checkable — so every number in the narrative is looked up,
 * and any figure that cannot be traced to the supplied snapshot is reported.
 * <p>
 * This is a check on <em>what was said</em>, never on the topic. The validator never rewrites the
 * narrative; it reports what could not be substantiated, and the caller decides whether to withhold
 * the whole response.
 */
@Component
public class NarrativeClaimValidator {

    /**
     * Numbers in the narrative, including thousands separators and decimals.
     * <p>
     * Percentages and plain counts are captured the same way: a bare number is a claim regardless of
     * the unit that follows it.
     */
    private static final Pattern NUMBER = Pattern.compile("\\b\\d[\\d,]*(?:\\.\\d+)?\\b");

    /**
     * Numbers that are not metric claims and must not be flagged.
     * <p>
     * Small integers appear as ordinals ("the top 3 corridors"), years, and list positions. Flagging
     * those would make the validator noise, and a check that cries wolf gets switched off.
     */
    private static final int ORDINAL_CEILING = 12;

    /**
     * Validates a narrative against the metric values it was allowed to use.
     *
     * @param narrative       the generated text
     * @param suppliedMetrics metric id to value, exactly as given to the model
     * @return the outcome, listing any figure that could not be traced
     */
    public ValidationOutcome validate(String narrative, Map<String, Double> suppliedMetrics) {
        if (narrative == null || narrative.isBlank()) {
            return new ValidationOutcome(false, List.of(),
                    "The narrative is empty, so nothing could be validated.");
        }
        if (suppliedMetrics == null || suppliedMetrics.isEmpty()) {
            // With no supplied figures there is nothing a number could be traced to, so any number
            // is unsubstantiated.
            List<String> claimed = extractNumbers(narrative);
            if (claimed.isEmpty()) {
                return new ValidationOutcome(true, List.of(),
                        "No figures were claimed, and none were supplied.");
            }
            return new ValidationOutcome(false, claimed,
                    "The narrative states figures but no metric snapshot was supplied.");
        }

        List<String> unsubstantiated = new ArrayList<>();
        for (String claim : extractNumbers(narrative)) {
            Double value = parse(claim);
            if (value == null) {
                continue;
            }
            // Ordinals, years and list positions are not metric claims.
            if (isNonMetricNumber(value)) {
                continue;
            }
            if (!matchesAnyMetric(value, suppliedMetrics)) {
                unsubstantiated.add(claim);
            }
        }

        if (!unsubstantiated.isEmpty()) {
            return new ValidationOutcome(false, unsubstantiated,
                    "The narrative states figures that were not supplied: "
                            + String.join(", ", unsubstantiated));
        }
        return new ValidationOutcome(true, List.of(),
                "Every figure in the narrative traces to a supplied metric.");
    }

    /** Every numeric claim in a narrative, in order of appearance. */
    public List<String> extractNumbers(String narrative) {
        if (narrative == null || narrative.isBlank()) {
            return List.of();
        }
        List<String> found = new ArrayList<>();
        Matcher matcher = NUMBER.matcher(narrative);
        while (matcher.find()) {
            found.add(matcher.group());
        }
        return found;
    }

    /**
     * Whether a claimed value matches a supplied metric.
     * <p>
     * Compared with a small tolerance because a model commonly rounds: "about 1.2M" for 1_204_533
     * is a reasonable summary, not a fabrication. The tolerance is deliberately tight — rounding to
     * one significant figure is fine, inventing a different magnitude is not.
     */
    private boolean matchesAnyMetric(double claimed, Map<String, Double> suppliedMetrics) {
        for (Double actual : suppliedMetrics.values()) {
            if (actual == null) {
                continue;
            }
            if (approximatelyEqual(claimed, actual)) {
                return true;
            }
            // A percentage may be stated as "45%" for a metric recorded as 0.45. This allowance is
            // applied ONLY to a fraction-valued metric: applying it to a count would make any figure
            // exactly 100x the truth match, which is a real hole rather than a rounding tolerance.
            if (isFraction(actual) && approximatelyEqual(claimed, actual * 100)) {
                return true;
            }
            // A model may summarise a large count in thousands.
            if (isLargeCount(actual) && approximatelyEqual(claimed, actual / 1_000)) {
                return true;
            }
        }
        return false;
    }

    /** A metric expressed as a fraction, e.g. a rate of 0.87. */
    private static boolean isFraction(double value) {
        return value >= 0 && value <= 1;
    }

    /** A count large enough that summarising it in thousands is a reasonable abbreviation. */
    private static boolean isLargeCount(double value) {
        return value >= 10_000;
    }

    private static boolean approximatelyEqual(double a, double b) {
        if (b == 0) {
            return Math.abs(a) < 0.5;
        }
        return Math.abs(a - b) / Math.abs(b) <= RELATIVE_TOLERANCE;
    }

    /** Five percent: enough for rounding, too tight to hide a different figure. */
    static final double RELATIVE_TOLERANCE = 0.05;

    /**
     * Whether a number is a non-metric use of a digit.
     * <p>
     * Small integers are ordinals or list positions ("top 3 corridors"), and a four-digit number in
     * the 1900-2100 range is a year. Neither is a KPI claim.
     */
    private static boolean isNonMetricNumber(double value) {
        if (value == Math.floor(value) && value >= 0 && value <= ORDINAL_CEILING) {
            return true;
        }
        return value == Math.floor(value) && value >= 1900 && value <= 2100;
    }

    private static Double parse(String claim) {
        try {
            return Double.parseDouble(claim.replace(",", ""));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * The validation result.
     *
     * @param valid            whether every figure traced to a supplied metric
     * @param unsubstantiated  the figures that did not
     * @param message          an explanation for the operator
     */
    public record ValidationOutcome(boolean valid, List<String> unsubstantiated, String message) {
    }
}
