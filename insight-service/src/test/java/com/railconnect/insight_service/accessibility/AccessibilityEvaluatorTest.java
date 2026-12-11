package com.railconnect.insight_service.accessibility;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Verifies deterministic accessibility evaluation.
 * <p>
 * The property that carries the most weight: <b>missing data is {@code UNKNOWN}, never
 * {@code PASS}</b>. A passenger who needs step-free access must not be told a route is suitable
 * because nobody recorded whether the station has a lift. The absence of a finding is not a finding.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Accessibility evaluator")
class AccessibilityEvaluatorTest {

    @Mock
    private StationAccessibilityAttributeRepository attributeRepository;

    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");
    private static final String STATION = "NDLS";

    private AccessibilityEvaluator evaluator;

    @BeforeEach
    void setUp() {
        evaluator = new AccessibilityEvaluator(attributeRepository, Clock.fixed(NOW, ZoneOffset.UTC));
        lenient().when(attributeRepository.findByStationCode(anyString())).thenReturn(List.of());
    }

    private StationAccessibilityAttributeEntity attribute(StationAccessibilityAttribute type,
                                                          boolean present, Instant validTo) {
        StationAccessibilityAttributeEntity e = new StationAccessibilityAttributeEntity();
        e.setStationCode(STATION);
        e.setAttribute(type);
        e.setAvailability(present ? "PRESENT" : "ABSENT");
        e.setSource("station-survey");
        e.setVerifiedAt(NOW.minus(Duration.ofDays(1)));
        e.setValidTo(validTo);
        return e;
    }

    private void stationHas(StationAccessibilityAttributeEntity... attributes) {
        when(attributeRepository.findByStationCode(STATION)).thenReturn(List.of(attributes));
    }

    // ------------------------------------------------------------ the critical property

    @Test
    @DisplayName("no recorded attribute yields UNKNOWN, never PASS")
    void missingDataYieldsUnknown() {
        // The station has no recorded attributes at all.
        var outcome = evaluator.evaluate(AccessibilityNeed.STEP_FREE_REQUIRED, STATION);

        // Telling a passenger a route is suitable because nobody recorded otherwise is the failure
        // this rule exists to prevent.
        assertEquals(AccessibilityOutcome.UNKNOWN, outcome);
        assertFalse(outcome == AccessibilityOutcome.PASS);
    }

    @Test
    @DisplayName("an expired record yields UNKNOWN, not the stale finding")
    void expiredRecordYieldsUnknown() {
        // A lift removed two years ago must not still read as present.
        stationHas(attribute(StationAccessibilityAttribute.STEP_FREE_ACCESS, true,
                NOW.minus(Duration.ofDays(1))));

        assertEquals(AccessibilityOutcome.UNKNOWN,
                evaluator.evaluate(AccessibilityNeed.STEP_FREE_REQUIRED, STATION));
    }

    @Test
    @DisplayName("a future-dated record yields UNKNOWN")
    void futureDatedRecordYieldsUnknown() {
        StationAccessibilityAttributeEntity future =
                attribute(StationAccessibilityAttribute.STEP_FREE_ACCESS, true, null);
        future.setValidFrom(NOW.plus(Duration.ofDays(1)));
        stationHas(future);

        assertEquals(AccessibilityOutcome.UNKNOWN,
                evaluator.evaluate(AccessibilityNeed.STEP_FREE_REQUIRED, STATION));
    }

    @Test
    @DisplayName("a record for a different attribute does not satisfy the need")
    void unrelatedAttributeDoesNotSatisfy() {
        // The station has a tactile paving record, but the passenger needs step-free access.
        stationHas(attribute(StationAccessibilityAttribute.TACTILE_PAVING, true, null));

        assertEquals(AccessibilityOutcome.UNKNOWN,
                evaluator.evaluate(AccessibilityNeed.STEP_FREE_REQUIRED, STATION));
    }

    // ------------------------------------------------------------ pass and fail

    @Test
    @DisplayName("a verified present attribute passes")
    void verifiedPresentPasses() {
        stationHas(attribute(StationAccessibilityAttribute.STEP_FREE_ACCESS, true, null));

        assertEquals(AccessibilityOutcome.PASS,
                evaluator.evaluate(AccessibilityNeed.STEP_FREE_REQUIRED, STATION));
    }

    @Test
    @DisplayName("a verified absent attribute fails")
    void verifiedAbsentFails() {
        stationHas(attribute(StationAccessibilityAttribute.STEP_FREE_ACCESS, false, null));

        // A verified "no lift" is a real finding, distinct from "we do not know".
        assertEquals(AccessibilityOutcome.FAIL,
                evaluator.evaluate(AccessibilityNeed.STEP_FREE_REQUIRED, STATION));
    }

    @Test
    @DisplayName("any one of several satisfying provisions passes")
    void anySatisfyingProvisionPasses() {
        // Low-vision support is satisfied by tactile paving, braille signage or audio announcements.
        stationHas(attribute(StationAccessibilityAttribute.AUDIO_ANNOUNCEMENT, true, null));

        assertEquals(AccessibilityOutcome.PASS,
                evaluator.evaluate(AccessibilityNeed.LOW_VISION_SUPPORT, STATION));
    }

    @Test
    @DisplayName("a present provision wins over an absent one for the same need")
    void presentWinsOverAbsent() {
        stationHas(
                attribute(StationAccessibilityAttribute.TACTILE_PAVING, false, null),
                attribute(StationAccessibilityAttribute.AUDIO_ANNOUNCEMENT, true, null));

        // One usable provision is enough; the passenger does not need all of them.
        assertEquals(AccessibilityOutcome.PASS,
                evaluator.evaluate(AccessibilityNeed.LOW_VISION_SUPPORT, STATION));
    }

    @Test
    @DisplayName("a null need or station yields UNKNOWN")
    void nullInputsYieldUnknown() {
        assertEquals(AccessibilityOutcome.UNKNOWN, evaluator.evaluate(null, STATION));
        assertEquals(AccessibilityOutcome.UNKNOWN, evaluator.evaluate(AccessibilityNeed.STEP_FREE_REQUIRED, null));
        assertEquals(AccessibilityOutcome.UNKNOWN, evaluator.evaluate(AccessibilityNeed.STEP_FREE_REQUIRED, "  "));
    }

    // ------------------------------------------------------------ assessment

    @Test
    @DisplayName("no stated needs is suitable without checking anything")
    void noNeedsIsSuitable() {
        var assessment = evaluator.assess(Set.of(), List.of(STATION));

        assertTrue(assessment.suitable());
        assertEquals(AccessibilityOutcome.PASS, assessment.overall());
    }

    @Test
    @DisplayName("all needs verified present is suitable")
    void allNeedsPresentIsSuitable() {
        stationHas(
                attribute(StationAccessibilityAttribute.STEP_FREE_ACCESS, true, null),
                attribute(StationAccessibilityAttribute.WHEELCHAIR_SPACE, true, null));

        var assessment = evaluator.assess(
                Set.of(AccessibilityNeed.STEP_FREE_REQUIRED, AccessibilityNeed.WHEELCHAIR_SPACE_REQUIRED),
                List.of(STATION));

        assertTrue(assessment.suitable());
    }

    @Test
    @DisplayName("an UNKNOWN need makes the journey unsuitable")
    void unknownMakesUnsuitable() {
        // Only the wheelchair space is recorded; step-free access is unknown.
        stationHas(attribute(StationAccessibilityAttribute.WHEELCHAIR_SPACE, true, null));

        var assessment = evaluator.assess(
                Set.of(AccessibilityNeed.STEP_FREE_REQUIRED, AccessibilityNeed.WHEELCHAIR_SPACE_REQUIRED),
                List.of(STATION));

        // UNKNOWN is treated as a failure, so an unverified route is withheld rather than
        // recommended.
        assertFalse(assessment.suitable());
        assertEquals(AccessibilityOutcome.UNKNOWN, assessment.overall());
    }

    @Test
    @DisplayName("a FAIL makes the journey unsuitable")
    void failMakesUnsuitable() {
        stationHas(attribute(StationAccessibilityAttribute.STEP_FREE_ACCESS, false, null));

        var assessment = evaluator.assess(Set.of(AccessibilityNeed.STEP_FREE_REQUIRED), List.of(STATION));

        assertFalse(assessment.suitable());
        assertEquals(AccessibilityOutcome.FAIL, assessment.overall());
    }

    @Test
    @DisplayName("FAIL is reported over UNKNOWN when both occur")
    void failIsReportedOverUnknown() {
        // Step-free access is verified absent; wheelchair space is unknown.
        stationHas(attribute(StationAccessibilityAttribute.STEP_FREE_ACCESS, false, null));

        var assessment = evaluator.assess(
                Set.of(AccessibilityNeed.STEP_FREE_REQUIRED, AccessibilityNeed.WHEELCHAIR_SPACE_REQUIRED),
                List.of(STATION));

        // A verified absence is a more definite reason than an absence of data, and serves the
        // passenger better than "we do not know".
        assertEquals(AccessibilityOutcome.FAIL, assessment.overall());
    }

    @Test
    @DisplayName("every station on the journey is checked")
    void everyStationIsChecked() {
        // Present at the origin, but the destination has no record.
        when(attributeRepository.findByStationCode("NDLS"))
                .thenReturn(List.of(attribute(StationAccessibilityAttribute.STEP_FREE_ACCESS, true, null)));
        when(attributeRepository.findByStationCode("MMCT")).thenReturn(List.of());

        var assessment = evaluator.assess(
                Set.of(AccessibilityNeed.STEP_FREE_REQUIRED), List.of("NDLS", "MMCT"));

        // A journey is only suitable if every station on it is.
        assertFalse(assessment.suitable());
        assertEquals(AccessibilityOutcome.UNKNOWN, assessment.overall());
    }

    @Test
    @DisplayName("an empty station list is UNKNOWN, not suitable")
    void emptyStationListIsUnknown() {
        // Nothing can be verified, so nothing may be asserted.
        var assessment = evaluator.assess(Set.of(AccessibilityNeed.STEP_FREE_REQUIRED), List.of());

        assertFalse(assessment.suitable());
        assertEquals(AccessibilityOutcome.UNKNOWN, assessment.overall());
    }

    @Test
    @DisplayName("a null station list is UNKNOWN, not suitable")
    void nullStationListIsUnknown() {
        assertFalse(evaluator.assess(Set.of(AccessibilityNeed.STEP_FREE_REQUIRED), null).suitable());
    }

    @Test
    @DisplayName("the assessment explains itself")
    void assessmentExplainsItself() {
        stationHas(attribute(StationAccessibilityAttribute.STEP_FREE_ACCESS, false, null));

        var assessment = evaluator.assess(Set.of(AccessibilityNeed.STEP_FREE_REQUIRED), List.of(STATION));

        assertTrue(assessment.message().contains("does not meet"));
        assertFalse(assessment.results().isEmpty(), "each need/station pair is recorded");
    }

    @Test
    @DisplayName("isSuitable matches the assessment")
    void isSuitableMatchesAssessment() {
        stationHas(attribute(StationAccessibilityAttribute.STEP_FREE_ACCESS, true, null));

        assertTrue(evaluator.isSuitable(Set.of(AccessibilityNeed.STEP_FREE_REQUIRED), List.of(STATION)));
    }

    @Test
    @DisplayName("evaluation is deterministic")
    void evaluationIsDeterministic() {
        stationHas(attribute(StationAccessibilityAttribute.STEP_FREE_ACCESS, true, null));

        var first = evaluator.assess(Set.of(AccessibilityNeed.STEP_FREE_REQUIRED), List.of(STATION));
        var second = evaluator.assess(Set.of(AccessibilityNeed.STEP_FREE_REQUIRED), List.of(STATION));

        assertEquals(first.suitable(), second.suitable());
        assertEquals(first.overall(), second.overall());
    }
}
