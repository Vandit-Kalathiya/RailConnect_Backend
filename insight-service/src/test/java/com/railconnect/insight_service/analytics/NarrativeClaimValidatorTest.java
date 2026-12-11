package com.railconnect.insight_service.analytics;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies narrative claim validation.
 * <p>
 * The failure this prevents: a model asked to review KPIs can produce a fluent paragraph containing
 * a number that appears nowhere in the data. A confident figure in an executive summary is acted on,
 * which is why every number is traced back to the snapshot it was given.
 */
@DisplayName("Narrative claim validator")
class NarrativeClaimValidatorTest {

    private final NarrativeClaimValidator validator = new NarrativeClaimValidator();

    private static final Map<String, Double> METRICS = Map.of(
            "total_bookings", 14520.0,
            "total_revenue", 18250000.0,
            "punctuality_rate", 0.87,
            "average_delay_minutes", 23.5);

    // ------------------------------------------------------------ substantiated claims

    @Test
    @DisplayName("a narrative using only supplied figures validates")
    void suppliedFiguresValidate() {
        var outcome = validator.validate(
                "Punctuality held at 87% with an average delay of 23.5 minutes.", METRICS);

        assertTrue(outcome.valid(), outcome.message());
        assertTrue(outcome.unsubstantiated().isEmpty());
    }

    @Test
    @DisplayName("a rounded figure validates")
    void roundedFigureValidates() {
        // "about 14,500" for 14,520 is a reasonable summary, not a fabrication.
        var outcome = validator.validate("Roughly 14,500 bookings were recorded.", METRICS);

        assertTrue(outcome.valid(), outcome.message());
    }

    @Test
    @DisplayName("a percentage stated for a fractional metric validates")
    void percentageForFractionValidates() {
        // The metric is 0.87; the narrative says 87%.
        var outcome = validator.validate("Punctuality reached 87 percent.", METRICS);

        assertTrue(outcome.valid(), outcome.message());
    }

    @Test
    @DisplayName("a figure summarised in thousands validates")
    void thousandsSummaryValidates() {
        // 18,250,000 summarised as 18,250 thousand.
        var outcome = validator.validate("Revenue reached 18,250 thousand rupees.", METRICS);

        assertTrue(outcome.valid(), outcome.message());
    }

    // ------------------------------------------------------------ fabricated claims

    @Test
    @DisplayName("a fabricated figure is rejected")
    void fabricatedFigureIsRejected() {
        // 99,999 appears nowhere in the supplied metrics.
        var outcome = validator.validate("The network handled 99,999 bookings this week.", METRICS);

        assertFalse(outcome.valid());
        assertTrue(outcome.unsubstantiated().contains("99,999"));
    }

    @Test
    @DisplayName("a figure of the wrong magnitude is rejected")
    void wrongMagnitudeIsRejected() {
        // 1,452,000 is ten times the real 14,520 — a rounding tolerance must not absorb that.
        var outcome = validator.validate("Bookings reached 1,452,000.", METRICS);

        assertFalse(outcome.valid());
    }

    @Test
    @DisplayName("a good narrative with one bad figure is rejected")
    void oneBadFigureRejectsTheWholeNarrative() {
        var outcome = validator.validate(
                "Punctuality held at 87% while delays averaged 23.5 minutes, affecting 777,888 passengers.",
                METRICS);

        // The response is withheld rather than partially trusted: an operator cannot tell which
        // parts of a fluent paragraph are grounded.
        assertFalse(outcome.valid());
        assertEquals(1, outcome.unsubstantiated().size());
        assertEquals("777,888", outcome.unsubstantiated().get(0));
    }

    @Test
    @DisplayName("any figure without a supplied snapshot is rejected")
    void figuresWithoutSnapshotAreRejected() {
        var outcome = validator.validate("Delays rose to 45 minutes.", Map.of());

        assertFalse(outcome.valid());
        assertTrue(outcome.message().contains("no metric snapshot"));
    }

    // ------------------------------------------------------------ non-metric numbers

    @Test
    @DisplayName("ordinals are not treated as metric claims")
    void ordinalsAreNotClaims() {
        // "top 3 corridors" is a list position, not a KPI. Flagging it would make the validator
        // noise, and a check that cries wolf gets switched off.
        var outcome = validator.validate(
                "The top 3 corridors accounted for most of the 23.5 minute average delay.", METRICS);

        assertTrue(outcome.valid(), outcome.message());
    }

    @Test
    @DisplayName("years are not treated as metric claims")
    void yearsAreNotClaims() {
        var outcome = validator.validate(
                "Since 2024, punctuality has held at 87%.", METRICS);

        assertTrue(outcome.valid(), outcome.message());
    }

    // ------------------------------------------------------------ extraction

    @Test
    @DisplayName("numbers are extracted in order")
    void numbersAreExtractedInOrder() {
        var numbers = validator.extractNumbers("Bookings 14,520 and revenue 18,250,000.");

        assertEquals(2, numbers.size());
        assertEquals("14,520", numbers.get(0));
        assertEquals("18,250,000", numbers.get(1));
    }

    @Test
    @DisplayName("decimals are extracted whole")
    void decimalsAreExtracted() {
        assertEquals(1, validator.extractNumbers("Delay averaged 23.5 minutes.").size());
        assertEquals("23.5", validator.extractNumbers("Delay averaged 23.5 minutes.").get(0));
    }

    @Test
    @DisplayName("a narrative with no numbers and no metrics validates")
    void noNumbersValidates() {
        // Nothing was claimed, so nothing could be unsubstantiated.
        assertTrue(validator.validate("Operations were broadly normal.", Map.of()).valid());
    }

    @Test
    @DisplayName("an empty narrative is reported as unvalidatable")
    void emptyNarrativeIsReported() {
        assertFalse(validator.validate("", METRICS).valid());
        assertFalse(validator.validate(null, METRICS).valid());
    }

    @Test
    @DisplayName("extraction on blank input yields nothing")
    void extractionOnBlankYieldsNothing() {
        assertTrue(validator.extractNumbers(null).isEmpty());
        assertTrue(validator.extractNumbers("").isEmpty());
    }

    // ------------------------------------------------------------ null metric values

    @Test
    @DisplayName("a null metric value does not validate everything")
    void nullMetricValueDoesNotMatchEverything() {
        Map<String, Double> withNull = new java.util.HashMap<>();
        withNull.put("total_bookings", null);

        // A null actual must not be treated as matching, or every figure would validate against it.
        var outcome = validator.validate("Bookings reached 99,999.", withNull);

        assertFalse(outcome.valid());
    }
}
