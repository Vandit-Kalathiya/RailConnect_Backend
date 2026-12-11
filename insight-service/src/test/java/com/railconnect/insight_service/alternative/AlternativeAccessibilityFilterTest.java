package com.railconnect.insight_service.alternative;

import com.railconnect.insight_service.accessibility.AccessibilityEvaluator;
import com.railconnect.insight_service.accessibility.AccessibilityNeed;
import com.railconnect.insight_service.accessibility.AccessibilityOutcome;
import com.railconnect.insight_service.accessibility.AccessibilityProfileService;
import com.railconnect.insight_service.ai.tools.CatalogServiceClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Verifies accessibility filtering on the alternatives path (T24 + T19).
 * <p>
 * The gap this closes: {@code AccessibilityEvaluator} was implemented and tested but never called by
 * {@code AlternativeSearchService}, so a passenger who needs step-free access was still offered
 * journeys they cannot use.
 * <p>
 * The property under test: accessibility is a <b>hard filter applied before ranking</b>, not a score
 * penalty. An option that fails a stated need is not a worse answer — it is not an answer, and
 * letting it surface because better options are scarce would strand a passenger at a station they
 * cannot use.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Alternatives accessibility filter")
class AlternativeAccessibilityFilterTest {

    @Mock
    private CatalogServiceClient catalogServiceClient;
    @Mock
    private AccessibilityEvaluator accessibilityEvaluator;
    @Mock
    private AccessibilityProfileService accessibilityProfileService;

    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");
    private static final String DATE = "2026-12-20";

    private AlternativeSearchService service;

    @BeforeEach
    void setUp() {
        service = new AlternativeSearchService(catalogServiceClient, new AlternativeRanker(),
                Clock.fixed(NOW, ZoneOffset.UTC), accessibilityEvaluator, accessibilityProfileService);
    }

    private void catalogReturns(String... trainNumbers) {
        var results = java.util.Arrays.stream(trainNumbers)
                .map(number -> new CatalogServiceClient.TrainSearchResult("id-" + number, number,
                        "Train " + number, "EXPRESS", "NDLS", "MMCT",
                        "2026-12-20T15:00:00Z", "2026-12-20T20:00:00Z", 300,
                        List.of(new CatalogServiceClient.AvailabilityInfo("id-" + number, "3A",
                                "AVAILABLE", 10, 0, 0))))
                .toList();
        when(catalogServiceClient.searchTrains(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(results));
    }

    private void callerNeedsStepFree() {
        when(accessibilityProfileService.needsFor("user-1"))
                .thenReturn(Set.of(AccessibilityNeed.STEP_FREE_REQUIRED));
    }

    private void assessmentIs(AccessibilityOutcome outcome) {
        when(accessibilityEvaluator.assess(any(), any())).thenReturn(
                new AccessibilityEvaluator.Assessment(outcome == AccessibilityOutcome.PASS, outcome,
                        List.of(), "test"));
    }

    // ------------------------------------------------------------ no needs means no filtering

    @Test
    @DisplayName("a caller with no stated needs sees every alternative")
    void noStatedNeedsFiltersNothing() {
        catalogReturns("A", "B");
        when(accessibilityProfileService.needsFor("user-1")).thenReturn(Set.of());

        var result = service.search("NDLS", "MMCT", DATE, "3A", null, null, "user-1");

        // An absent or unconsented profile must not change what the passenger sees.
        assertEquals(2, result.options().size());
    }

    // ------------------------------------------------------------ hard filtering

    @Test
    @DisplayName("an option failing a stated need is withheld")
    void failingOptionIsWithheld() {
        catalogReturns("A", "B");
        callerNeedsStepFree();
        // The first assessment fails, the second passes.
        when(accessibilityEvaluator.assess(any(), any()))
                .thenReturn(new AccessibilityEvaluator.Assessment(false, AccessibilityOutcome.FAIL,
                        List.of(), "not suitable"))
                .thenReturn(new AccessibilityEvaluator.Assessment(true, AccessibilityOutcome.PASS,
                        List.of(), "suitable"));

        var result = service.search("NDLS", "MMCT", DATE, "3A", null, null, "user-1");

        assertEquals(1, result.options().size());
        assertTrue(result.available());
    }

    @Test
    @DisplayName("an UNKNOWN assessment withholds the option exactly as FAIL does")
    void unknownWithholdsTheOption() {
        catalogReturns("A");
        callerNeedsStepFree();
        // The station's accessibility is unrecorded. The absence of a finding is not a finding, so
        // the option is withheld rather than offered as probably fine.
        assessmentIs(AccessibilityOutcome.UNKNOWN);

        var result = service.search("NDLS", "MMCT", DATE, "3A", null, null, "user-1");

        assertTrue(result.options().isEmpty(),
                "an unverified route must not be offered to a passenger who needs step-free access");
    }

    @Test
    @DisplayName("every option withheld yields an explanatory message, not a silent empty list")
    void allWithheldExplainsItself() {
        catalogReturns("A", "B");
        callerNeedsStepFree();
        assessmentIs(AccessibilityOutcome.FAIL);

        var result = service.search("NDLS", "MMCT", DATE, "3A", null, null, "user-1");

        assertTrue(result.options().isEmpty());
        // A silent empty list looks like "no trains run"; the passenger needs to know why.
        assertTrue(result.message().contains("accessibility"));
    }

    @Test
    @DisplayName("a passing assessment keeps the option")
    void passingAssessmentKeepsTheOption() {
        catalogReturns("A");
        callerNeedsStepFree();
        assessmentIs(AccessibilityOutcome.PASS);

        var result = service.search("NDLS", "MMCT", DATE, "3A", null, null, "user-1");

        assertEquals(1, result.options().size());
    }

    // ------------------------------------------------------------ interaction with existing filters

    @Test
    @DisplayName("accessibility filtering happens after the other eligibility filters")
    void filteringComposesWithOtherFilters() {
        catalogReturns("ORIGINAL", "OTHER");
        callerNeedsStepFree();
        assessmentIs(AccessibilityOutcome.PASS);

        // The original train is excluded before accessibility is considered, so only one option
        // reaches the evaluator.
        var result = service.search("NDLS", "MMCT", DATE, "3A", "ORIGINAL", null, "user-1");

        assertEquals(1, result.options().size());
        assertEquals("OTHER", result.options().get(0).trainNumber());
    }

    @Test
    @DisplayName("a failed search is returned as a failure, not as an empty filtered list")
    void failedSearchIsNotFiltered() {
        // The catalog is unreachable.
        when(catalogServiceClient.searchTrains(anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty());
        callerNeedsStepFree();

        var result = service.search("NDLS", "MMCT", DATE, "3A", null, null, "user-1");

        // "We could not check" must stay distinct from "none meet your needs".
        assertFalse(result.available());
        assertTrue(result.message().contains("unavailable"));
    }

    @Test
    @DisplayName("the caller identity is used to resolve needs")
    void callerIdentityResolvesNeeds() {
        catalogReturns("A");
        assessmentIs(AccessibilityOutcome.PASS);

        service.search("NDLS", "MMCT", DATE, "3A", null, null, "user-42");

        org.mockito.Mockito.verify(accessibilityProfileService).needsFor("user-42");
    }

    @Test
    @DisplayName("both stations on the journey are assessed")
    void bothStationsAreAssessed() {
        catalogReturns("A");
        callerNeedsStepFree();
        assessmentIs(AccessibilityOutcome.PASS);

        service.search("NDLS", "MMCT", DATE, "3A", null, null, "user-1");

        // A passenger who cannot use the destination has not been helped by an accessible origin.
        var captor = org.mockito.ArgumentCaptor.forClass(List.class);
        org.mockito.Mockito.verify(accessibilityEvaluator).assess(any(), captor.capture());
        assertEquals(List.of("NDLS", "MMCT"), captor.getValue());
    }
}
