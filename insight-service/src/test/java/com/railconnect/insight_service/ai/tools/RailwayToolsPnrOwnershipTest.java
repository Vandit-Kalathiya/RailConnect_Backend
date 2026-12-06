package com.railconnect.insight_service.ai.tools;

import com.railconnect.insight_service.ai.config.AiProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The PNR tool must never return private booking data to an anonymous turn, and must
 * attribute an authenticated lookup to that caller.
 */
@ExtendWith(MockitoExtension.class)
class RailwayToolsPnrOwnershipTest {

    @Mock
    private CatalogServiceClient catalogServiceClient;

    @Mock
    private BookingServiceClient bookingServiceClient;

    private final ToolInvocationTracker tracker = new ToolInvocationTracker();
    private final ToolCallerContext callerContext = new ToolCallerContext();

    @AfterEach
    void tearDown() {
        callerContext.clear();
    }

    private RailwayTools tools() {
        // checkPnrStatus is only reachable on a BOOKING_PNR turn; bind the intent the concierge
        // would have set so these tests exercise ownership logic rather than the tool allowlist.
        callerContext.setIntent(com.railconnect.insight_service.ai.policy.AiIntent.BOOKING_PNR);
        return new RailwayTools(catalogServiceClient, bookingServiceClient, tracker, callerContext);
    }

    private void stubBookingFound() {
        when(bookingServiceClient.getPnrStatus(eq("2849102847"), any())).thenReturn(Optional.of(
                new BookingServiceClient.PnrStatus("2849102847", "12951", "Rajdhani Express",
                        "NDLS", "MMCT", "2026-11-10", "3A", "GENERAL",
                        BigDecimal.valueOf(1850.00), "CONFIRMED")));
    }

    @Test
    void anonymousCallerIsRefusedAndBookingServiceIsNeverCalled() {
        callerContext.clear();

        String result = tools().checkPnrStatus("2849102847");

        assertTrue(result.toLowerCase().contains("sign in"),
                "Anonymous PNR lookup should ask the user to sign in, but was: " + result);
        verify(bookingServiceClient, never()).getPnrStatus(any(), any());
    }

    @Test
    void authenticatedCallerIsPassedThroughToBookingService() {
        callerContext.setCaller("user-1");
        stubBookingFound();

        String result = tools().checkPnrStatus("2849102847");

        assertTrue(result.contains("2849102847"));
        verify(bookingServiceClient).getPnrStatus("2849102847", "user-1");
    }

    @Test
    void notFoundResponseDoesNotRevealWhetherTheBookingExistsForSomeoneElse() {
        callerContext.setCaller("user-1");
        when(bookingServiceClient.getPnrStatus(eq("9999999999"), any())).thenReturn(Optional.empty());

        String result = tools().checkPnrStatus("9999999999");

        // Must not distinguish "no such booking" from "not yours".
        assertTrue(result.toLowerCase().contains("does not belong to you"), "was: " + result);
        assertFalse(result.toLowerCase().contains("unavailable"), "was: " + result);
    }
}
