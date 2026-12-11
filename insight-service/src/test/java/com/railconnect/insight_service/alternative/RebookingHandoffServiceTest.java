package com.railconnect.insight_service.alternative;

import com.railconnect.insight_service.ai.config.AiProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the T20 handoff, which is the deliverable the gate resolved to.
 * <p>
 * The T20 pre-check found booking-service exposes create, confirm and cancel only — no rebook,
 * exchange or swap — so the assisted-rebooking state machine cannot be implemented safely. The
 * specification's instruction for that case is handoff mode, and these tests hold that decision in
 * place: the platform builds a link into the real booking flow rather than simulating a write it
 * cannot perform.
 */
@DisplayName("Rebooking handoff")
class RebookingHandoffServiceTest {

    private RebookingHandoffService service;

    @BeforeEach
    void setUp() {
        AiProperties properties = new AiProperties();
        service = new RebookingHandoffService(properties);
    }

    @Test
    @DisplayName("a valid request produces a handoff in OFFICIAL_HANDOFF mode")
    void validRequestProducesHandoff() {
        var handoff = service.buildHandoff("12951", "2026-12-20", "3A", "NDLS", "MMCT");

        assertTrue(handoff.available());
        // The only mode the platform supports, because the write APIs it would need do not exist.
        assertEquals(RebookingHandoffService.Mode.OFFICIAL_HANDOFF, handoff.mode());
        assertNotNull(handoff.url());
        assertNull(handoff.rejectionReason());
    }

    @Test
    @DisplayName("the handoff pre-fills the verified train, date and class")
    void handoffPrefillsVerifiedParameters() {
        var handoff = service.buildHandoff("12951", "2026-12-20", "3A", "NDLS", "MMCT");

        // Pre-filling means the passenger does not re-enter details, and cannot be handed off to a
        // search for a train that does not exist.
        assertTrue(handoff.url().contains("trainNumber=12951"));
        assertTrue(handoff.url().contains("travelDate=2026-12-20"));
        assertTrue(handoff.url().contains("travelClass=3A"));
        assertTrue(handoff.url().contains("origin=NDLS"));
        assertTrue(handoff.url().contains("destination=MMCT"));
    }

    @Test
    @DisplayName("the handoff explains that the change is made in the standard flow")
    void handoffExplainsTheFlow() {
        var handoff = service.buildHandoff("12951", "2026-12-20", "3A", null, null);

        // The passenger must not be left believing the platform has already changed their booking.
        assertTrue(handoff.message().contains("does not modify"),
                "the message must state plainly that no automatic change is made");
    }

    @Test
    @DisplayName("optional parameters are omitted rather than sent empty")
    void optionalParametersAreOmitted() {
        var handoff = service.buildHandoff("12951", "2026-12-20", null, null, null);

        assertTrue(handoff.available());
        assertFalse(handoff.url().contains("travelClass="));
        assertFalse(handoff.url().contains("origin="));
    }

    @Test
    @DisplayName("a missing date is rejected rather than defaulted")
    void missingDateIsRejected() {
        // Defaulting to today would drop the passenger into a search for the wrong day.
        var handoff = service.buildHandoff("12951", null, "3A", "NDLS", "MMCT");

        assertFalse(handoff.available());
        assertNull(handoff.url());
        assertTrue(handoff.rejectionReason().contains("travel date"));
    }

    @Test
    @DisplayName("a malformed date is rejected before it reaches the booking flow")
    void malformedDateIsRejected() {
        var handoff = service.buildHandoff("12951", "next Friday", "3A", "NDLS", "MMCT");

        assertFalse(handoff.available());
        assertTrue(handoff.rejectionReason().contains("yyyy-MM-dd"));
    }

    @Test
    @DisplayName("a missing train number is rejected")
    void missingTrainIsRejected() {
        assertFalse(service.buildHandoff(null, "2026-12-20", "3A", null, null).available());
        assertFalse(service.buildHandoff("  ", "2026-12-20", "3A", null, null).available());
    }

    @Test
    @DisplayName("assisted orchestration is not offered as a mode")
    void assistedOrchestrationIsNotUsed() {
        var handoff = service.buildHandoff("12951", "2026-12-20", "3A", "NDLS", "MMCT");

        // The enum carries the mode so the gate decision is explicit in the API contract, not just
        // in a comment: a client can see which behaviour it is getting.
        assertFalse(handoff.mode() == RebookingHandoffService.Mode.ASSISTED_ORCHESTRATION,
                "booking-service has no exchange operation, so orchestration cannot be offered");
    }

    @Test
    @DisplayName("parameters are URL-encoded")
    void parametersAreEncoded() {
        var handoff = service.buildHandoff("12951", "2026-12-20", "3A", "ND LS", "MM&CT");

        // An unencoded separator would truncate the query and silently change the search.
        assertFalse(handoff.url().contains("ND LS"));
        assertFalse(handoff.url().contains("MM&CT"));
        assertTrue(handoff.url().contains("ND+LS") || handoff.url().contains("ND%20LS"));
    }
}
