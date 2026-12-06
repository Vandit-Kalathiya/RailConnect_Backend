package com.railconnect.insight_service.ai.policy;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that model-supplied tool arguments are validated before any outbound call.
 * <p>
 * The model chooses these values, so they are untrusted. A hallucinated station code or a
 * wrong-format date must be rejected locally with a clear message rather than becoming a malformed
 * request to a downstream service.
 */
class AiInputBoundsTest {

    // ---------------------------------------------------------------- station codes

    @Test
    void validStationCodesPass() {
        assertNull(AiInputBounds.validateStationCode("NDLS"));
        assertNull(AiInputBounds.validateStationCode("MMCT"));
        assertNull(AiInputBounds.validateStationCode("ndls"), "lowercase is normalised, not rejected");
        assertNull(AiInputBounds.validateStationCode("  BCT  "));
        assertNull(AiInputBounds.validateStationCode("A1"));
    }

    @Test
    void invalidStationCodesAreRejected() {
        assertNotNull(AiInputBounds.validateStationCode(null));
        assertNotNull(AiInputBounds.validateStationCode(""));
        assertNotNull(AiInputBounds.validateStationCode("   "));
        assertNotNull(AiInputBounds.validateStationCode("N"), "single character is too short");
        assertNotNull(AiInputBounds.validateStationCode("NEW DELHI"), "spaces are not valid in a code");
        assertNotNull(AiInputBounds.validateStationCode("NDLS; DROP TABLE"),
                "a code with injected characters must be rejected");
        assertNotNull(AiInputBounds.validateStationCode("1NDLS"), "a code must start with a letter");
        assertNotNull(AiInputBounds.validateStationCode("ABCDEFGHIJK"), "11 characters is too long");
    }

    // ---------------------------------------------------------------- dates

    @Test
    void validTravelDatesPass() {
        assertNull(AiInputBounds.validateTravelDate(LocalDate.now().toString()));
        assertNull(AiInputBounds.validateTravelDate(LocalDate.now().plusDays(30).toString()));
        assertNull(AiInputBounds.validateTravelDate(LocalDate.now().plusDays(120).toString()));
    }

    @Test
    void pastDatesAreRejected() {
        assertNotNull(AiInputBounds.validateTravelDate(LocalDate.now().minusDays(1).toString()));
    }

    @Test
    void datesTooFarAheadAreRejected() {
        assertNotNull(AiInputBounds.validateTravelDate(LocalDate.now().plusDays(121).toString()));
    }

    @Test
    void malformedDatesAreRejectedWithAFormatHint() {
        String problem = AiInputBounds.validateTravelDate("23-10-2026");
        assertNotNull(problem);
        assertTrue(problem.contains("yyyy-MM-dd"), "the message should state the expected format");

        assertNotNull(AiInputBounds.validateTravelDate("tomorrow"));
        assertNotNull(AiInputBounds.validateTravelDate("2026-13-45"));
        assertNotNull(AiInputBounds.validateTravelDate(null));
        assertNotNull(AiInputBounds.validateTravelDate(""));
    }

    // ---------------------------------------------------------------- travel class

    @Test
    void validTravelClassesPass() {
        assertNull(AiInputBounds.validateTravelClass("3A"));
        assertNull(AiInputBounds.validateTravelClass("sl"), "lowercase is normalised");
        assertNull(AiInputBounds.validateTravelClass("1A"));
        assertNull(AiInputBounds.validateTravelClass("CC"));
    }

    @Test
    void unknownTravelClassesAreRejected() {
        assertNotNull(AiInputBounds.validateTravelClass("4A"));
        assertNotNull(AiInputBounds.validateTravelClass("FIRST"));
        assertNotNull(AiInputBounds.validateTravelClass(null));
        assertNotNull(AiInputBounds.validateTravelClass(""));
    }

    // ---------------------------------------------------------------- PNR

    @Test
    void validPnrPasses() {
        assertNull(AiInputBounds.validatePnr("2849102847"));
        assertNull(AiInputBounds.validatePnr("0000000000"));
    }

    @Test
    void malformedPnrIsRejected() {
        assertNotNull(AiInputBounds.validatePnr("12345"), "too short");
        assertNotNull(AiInputBounds.validatePnr("12345678901"), "too long");
        assertNotNull(AiInputBounds.validatePnr("28491O2847"), "letter O is not a digit");
        assertNotNull(AiInputBounds.validatePnr("2849-102847"));
        assertNotNull(AiInputBounds.validatePnr(null));
        assertNotNull(AiInputBounds.validatePnr(""));
    }

    // ---------------------------------------------------------------- result limits

    @Test
    void maxResultsIsBounded() {
        assertNull(AiInputBounds.validateMaxResults(null), "absent means use the default");
        assertNull(AiInputBounds.validateMaxResults(1));
        assertNull(AiInputBounds.validateMaxResults(AiInputBounds.MAX_RESULTS));
        assertNotNull(AiInputBounds.validateMaxResults(0));
        assertNotNull(AiInputBounds.validateMaxResults(-5));
        assertNotNull(AiInputBounds.validateMaxResults(AiInputBounds.MAX_RESULTS + 1));
    }

    @Test
    void clampMaxResultsKeepsRequestsInRange() {
        assertEquals(5, AiInputBounds.clampMaxResults(5, 3));
        assertEquals(3, AiInputBounds.clampMaxResults(null, 3));
        assertEquals(1, AiInputBounds.clampMaxResults(0, 3));
        assertEquals(1, AiInputBounds.clampMaxResults(-100, 3));
        assertEquals(AiInputBounds.MAX_RESULTS, AiInputBounds.clampMaxResults(9999, 3));
    }
}
