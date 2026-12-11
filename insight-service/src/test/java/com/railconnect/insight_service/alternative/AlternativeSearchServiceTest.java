package com.railconnect.insight_service.alternative;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Verifies alternative search: eligibility filtering and the distinction between "none exist" and
 * "the search could not be performed".
 * <p>
 * The property under test: an ineligible option is removed, not merely down-ranked. A filter that
 * only lowered a score would let an expired or already-departed train surface when better options
 * are scarce — and offering a train that has left is worse than offering nothing.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Alternative search")
class AlternativeSearchServiceTest {

    @Mock
    private CatalogServiceClient catalogServiceClient;

    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");
    private static final String DATE = "2026-12-20";

    private AlternativeSearchService service;

    @BeforeEach
    void setUp() {
        // No stated accessibility needs in these tests, so nothing is filtered by the evaluator;
        // the accessibility filtering itself is covered by AlternativeAccessibilityFilterTest.
        var profileService = org.mockito.Mockito.mock(com.railconnect.insight_service.accessibility.AccessibilityProfileService.class);
        when(profileService.needsFor(org.mockito.ArgumentMatchers.any()))
                .thenReturn(java.util.Set.of());
        service = new AlternativeSearchService(catalogServiceClient, new AlternativeRanker(),
                Clock.fixed(NOW, ZoneOffset.UTC),
                org.mockito.Mockito.mock(com.railconnect.insight_service.accessibility.AccessibilityEvaluator.class),
                profileService);
    }

    private CatalogServiceClient.TrainSearchResult train(String number, String departure, String arrival,
                                                         String status, Integer seats) {
        return new CatalogServiceClient.TrainSearchResult("id-" + number, number, "Train " + number,
                "EXPRESS", "NDLS", "MMCT", departure, arrival, 300,
                List.of(new CatalogServiceClient.AvailabilityInfo("id-" + number, "3A", status, seats, 0, 0)));
    }

    private void catalogReturns(CatalogServiceClient.TrainSearchResult... trains) {
        when(catalogServiceClient.searchTrains(anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(List.of(trains)));
    }

    // ------------------------------------------------------------ availability of the search itself

    @Test
    @DisplayName("an unreachable catalog reports unavailable, not empty")
    void unreachableCatalogIsUnavailable() {
        when(catalogServiceClient.searchTrains(anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty());

        var result = service.search("NDLS", "MMCT", DATE, "3A", null, null);

        // "We could not check" and "there are none" must not be the same answer: one means try
        // again, the other means make other plans.
        assertFalse(result.available());
        assertTrue(result.message().contains("unavailable"));
    }

    @Test
    @DisplayName("a genuine absence is available-but-empty, not unavailable")
    void emptyResultIsAvailableButEmpty() {
        catalogReturns();

        var result = service.search("NDLS", "MMCT", DATE, "3A", null, null);

        assertTrue(result.available(), "the search succeeded; it simply found nothing");
        assertTrue(result.options().isEmpty());
        assertTrue(result.message().contains("No alternative"));
    }

    @Test
    @DisplayName("a missing or malformed date is rejected rather than guessed")
    void missingDateIsRejected() {
        // Defaulting to today could send a passenger to the station on the wrong date.
        assertFalse(service.search("NDLS", "MMCT", null, "3A", null, null).available());
        assertFalse(service.search("NDLS", "MMCT", "", "3A", null, null).available());
        assertFalse(service.search("NDLS", "MMCT", "next Friday", "3A", null, null).available());
    }

    @Test
    @DisplayName("a missing origin or destination is rejected")
    void missingRouteIsRejected() {
        assertFalse(service.search(null, "MMCT", DATE, "3A", null, null).available());
        assertFalse(service.search("NDLS", "  ", DATE, "3A", null, null).available());
    }

    // ------------------------------------------------------------ hard filters

    @Test
    @DisplayName("the original train is excluded from its own alternatives")
    void originalTrainIsExcluded() {
        catalogReturns(
                train("12951", "2026-12-20T14:00:00Z", "2026-12-20T19:00:00Z", "AVAILABLE", 10),
                train("12002", "2026-12-20T15:00:00Z", "2026-12-20T20:00:00Z", "AVAILABLE", 10));

        var result = service.search("NDLS", "MMCT", DATE, "3A", "12951", null);

        assertEquals(1, result.options().size());
        assertEquals("12002", result.options().get(0).trainNumber());
    }

    @Test
    @DisplayName("a train already departed is filtered out, not merely down-ranked")
    void departedTrainIsFiltered() {
        catalogReturns(
                train("GONE", "2026-12-09T08:00:00Z", "2026-12-09T13:00:00Z", "AVAILABLE", 10),
                train("LATER", "2026-12-20T15:00:00Z", "2026-12-20T20:00:00Z", "AVAILABLE", 10));

        var result = service.search("NDLS", "MMCT", DATE, "3A", null, null);

        assertEquals(1, result.options().size(), "offering a train that has left is worse than nothing");
        assertEquals("LATER", result.options().get(0).trainNumber());
    }

    @Test
    @DisplayName("a train not quoting the requested class is filtered out")
    void wrongClassIsFiltered() {
        var wrongClass = new CatalogServiceClient.TrainSearchResult("id-X", "X", "Train X", "EXPRESS",
                "NDLS", "MMCT", "2026-12-20T15:00:00Z", "2026-12-20T20:00:00Z", 300,
                List.of(new CatalogServiceClient.AvailabilityInfo("id-X", "2A", "AVAILABLE", 5, 0, 0)));
        catalogReturns(wrongClass);

        var result = service.search("NDLS", "MMCT", DATE, "3A", null, null);

        assertTrue(result.options().isEmpty(),
                "a train in a class the passenger did not ask for is not an alternative");
    }

    @Test
    @DisplayName("a train with no quoted classes is filtered out")
    void noClassAvailabilitiesIsFiltered() {
        var noClasses = new CatalogServiceClient.TrainSearchResult("id-Y", "Y", "Train Y", "EXPRESS",
                "NDLS", "MMCT", "2026-12-20T15:00:00Z", "2026-12-20T20:00:00Z", 300, null);
        catalogReturns(noClasses);

        assertTrue(service.search("NDLS", "MMCT", DATE, "3A", null, null).options().isEmpty());
    }

    // ------------------------------------------------------------ provenance

    @Test
    @DisplayName("every quote carries a source time and an expiry")
    void quotesCarryProvenance() {
        catalogReturns(train("12002", "2026-12-20T15:00:00Z", "2026-12-20T20:00:00Z", "AVAILABLE", 10));

        var option = service.search("NDLS", "MMCT", DATE, "3A", null, null).options().get(0);

        assertEquals(NOW, option.sourceAsOf(), "a quote must say when it was observed");
        assertTrue(option.expiresAt().isAfter(NOW), "a quote must state when it stops being valid");
    }

    @Test
    @DisplayName("an unavailable fare stays null rather than being invented")
    void fareIsNotInvented() {
        catalogReturns(train("12002", "2026-12-20T15:00:00Z", "2026-12-20T20:00:00Z", "AVAILABLE", 10));

        var option = service.search("NDLS", "MMCT", DATE, "3A", null, null).options().get(0);

        // The catalog's availability payload carries no fare. Quoting a made-up price for a journey
        // the passenger is about to book is exactly the fabrication the blueprint forbids.
        assertNull(option.fare());
    }

    @Test
    @DisplayName("the seat count is taken from the catalog, not assumed")
    void seatCountComesFromTheCatalog() {
        catalogReturns(train("12002", "2026-12-20T15:00:00Z", "2026-12-20T20:00:00Z", "AVAILABLE", 7));

        var option = service.search("NDLS", "MMCT", DATE, "3A", null, null).options().get(0);

        assertEquals(7, option.confirmedSeats());
        assertTrue(option.isConfirmed());
    }

    @Test
    @DisplayName("the arrival delta is computed against the original arrival")
    void arrivalDeltaIsComputed() {
        catalogReturns(train("12002", "2026-12-20T15:00:00Z", "2026-12-20T20:00:00Z", "AVAILABLE", 10));
        Instant originalArrival = Instant.parse("2026-12-20T19:00:00Z");

        var option = service.search("NDLS", "MMCT", DATE, "3A", null, originalArrival).options().get(0);

        assertEquals(60L, option.arrivalDelta(), "arriving an hour later is a 60-minute delta");
    }

    @Test
    @DisplayName("the result is capped so a caller gets a shortlist, not a timetable")
    void resultsAreCapped() {
        CatalogServiceClient.TrainSearchResult[] many = new CatalogServiceClient.TrainSearchResult[8];
        for (int i = 0; i < many.length; i++) {
            many[i] = train("T" + i, "2026-12-20T1" + i + ":00:00Z", "2026-12-20T2" + i + ":00:00Z",
                    "AVAILABLE", 10);
        }
        catalogReturns(many);

        var result = service.search("NDLS", "MMCT", DATE, "3A", null, null);

        assertEquals(AlternativeSearchService.MAX_OPTIONS, result.options().size());
    }

    @Test
    @DisplayName("options come back ranked best-first")
    void optionsAreRanked() {
        catalogReturns(
                train("SLOW", "2026-12-20T10:00:00Z", "2026-12-20T20:00:00Z", "AVAILABLE", 10),
                train("FAST", "2026-12-20T10:00:00Z", "2026-12-20T15:00:00Z", "AVAILABLE", 10));

        var result = service.search("NDLS", "MMCT", DATE, "3A", null, null);

        assertEquals("FAST", result.options().get(0).trainNumber());
    }
}
