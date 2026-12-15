package com.railconnect.insight_service.ai.tools;

import com.railconnect.insight_service.ai.policy.AiIntent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies that tools refuse to run outside their intent's allowlist.
 * <p>
 * The allowlist decides which tools are <em>attached</em>, but a crafted prompt could still name an
 * unattached tool. This is the execution-time backstop: no outbound I/O happens for a disallowed call.
 */
@ExtendWith(MockitoExtension.class)
class RailwayToolsAllowlistTest {

    @Mock
    private CatalogServiceClient catalogServiceClient;
    @Mock
    private BookingServiceClient bookingServiceClient;
    @Mock
    private ToolInvocationTracker toolInvocationTracker;

    private ToolCallerContext toolCallerContext;
    private RailwayTools tools;

    @BeforeEach
    void setUp() {
        toolCallerContext = new ToolCallerContext();
        tools = new RailwayTools(catalogServiceClient, bookingServiceClient,
                toolInvocationTracker, toolCallerContext);
    }

    @AfterEach
    void tearDown() {
        toolCallerContext.clear();
    }

    @Test
    void pnrToolIsRefusedDuringASearchTurn() {
        toolCallerContext.setIntent(AiIntent.TRAIN_SEARCH);
        toolCallerContext.setCaller("user-1");

        String result = tools.checkPnrStatus("1234567890");

        assertTrue(result.contains("not available for this request"));
        verify(bookingServiceClient, never()).getPnrStatus(anyString(), anyString());
        verify(toolInvocationTracker, never()).record(anyString());
    }

    @Test
    void scheduleSearchIsRefusedDuringAPolicyTurn() {
        toolCallerContext.setIntent(AiIntent.RAILWAY_POLICY);

        String result = tools.searchTrainSchedules("NDLS", "BCT", "2026-12-20");

        assertTrue(result.contains("not available for this request"));
        verify(catalogServiceClient, never()).searchTrains(anyString(), anyString(), anyString());
        verify(toolInvocationTracker, never()).record(anyString());
    }

    @Test
    void stationToolIsRefusedDuringABookingTurn() {
        toolCallerContext.setIntent(AiIntent.BOOKING_PNR);
        toolCallerContext.setCaller("user-1");

        String result = tools.getStationDetails("NDLS");

        assertTrue(result.contains("not available for this request"));
        verify(catalogServiceClient, never()).getStation(anyString());
    }

    @Test
    void unboundIntentPermitsNothing() {
        // No intent bound means the turn is not a recognised AI turn; nothing may execute.
        String result = tools.searchTrainSchedules("NDLS", "BCT", "2026-12-20");

        assertTrue(result.contains("not available for this request"));
        verify(catalogServiceClient, never()).searchTrains(anyString(), anyString(), anyString());
    }

    @Test
    void outOfScopeIntentPermitsNothing() {
        toolCallerContext.setIntent(AiIntent.OUT_OF_SCOPE);

        assertTrue(tools.checkPnrStatus("1234567890").contains("not available for this request"));
        assertTrue(tools.searchTrainSchedules("NDLS", "BCT", "2026-12-20").contains("not available for this request"));
        assertTrue(tools.getStationDetails("NDLS").contains("not available for this request"));
        assertTrue(tools.checkSeatAvailability("t1", "2026-12-20", "3A").contains("not available for this request"));
    }

    @Test
    void permittedToolStillRefusesAnAnonymousPnrLookup() {
        // The allowlist passes, but the ownership rule must still hold.
        toolCallerContext.setIntent(AiIntent.BOOKING_PNR);
        // No caller bound: anonymous.

        String result = tools.checkPnrStatus("2849102847");

        assertTrue(result.contains("signed-in passenger"));
        verify(bookingServiceClient, never()).getPnrStatus(anyString(), anyString());
    }

    // ------------------------------------------------------------ budget enforcement

    @Test
    void toolsStopOnceTheStepBudgetIsExhausted() {
        toolCallerContext.setIntent(AiIntent.STATION_INFO);
        // A budget permitting exactly one step.
        toolCallerContext.setBudget(new com.railconnect.insight_service.ai.policy.AiTurnBudget(
                java.time.Duration.ofSeconds(30), 1, 8000));

        // First call consumes the only step and reaches the client.
        tools.getStationDetails("NDLS");

        // Second call must be refused by the budget, not by the allowlist.
        String second = tools.getStationDetails("BCT");
        assertTrue(second.contains("reached the limit"),
                "the second tool call should report budget exhaustion, but was: " + second);
    }

    @Test
    void exhaustedBudgetPreventsTheDownstreamCall() {
        toolCallerContext.setIntent(AiIntent.STATION_INFO);
        toolCallerContext.setBudget(new com.railconnect.insight_service.ai.policy.AiTurnBudget(
                java.time.Duration.ofSeconds(30), 1, 8000));

        tools.getStationDetails("NDLS");   // consumes the step
        tools.getStationDetails("BCT");    // refused

        // The catalog service is contacted exactly once, not twice.
        verify(catalogServiceClient, times(1)).getStation(anyString());
    }

    @Test
    void noBudgetBoundMeansUnbounded() {
        toolCallerContext.setIntent(AiIntent.STATION_INFO);
        // No budget set.

        tools.getStationDetails("NDLS");
        tools.getStationDetails("BCT");
        tools.getStationDetails("MMCT");

        verify(catalogServiceClient, times(3)).getStation(anyString());
    }

    // ------------------------------------------------------------ input validation

    @Test
    void malformedStationCodeIsRejectedBeforeTheClientIsCalled() {
        toolCallerContext.setIntent(AiIntent.STATION_INFO);

        String result = tools.getStationDetails("NOT A CODE");

        assertTrue(result.contains("not a valid station code"), "was: " + result);
        verify(catalogServiceClient, never()).getStation(anyString());
    }

    @Test
    void malformedDateIsRejectedBeforeTheClientIsCalled() {
        toolCallerContext.setIntent(AiIntent.TRAIN_SEARCH);

        String result = tools.searchTrainSchedules("NDLS", "BCT", "next Friday");

        assertTrue(result.contains("yyyy-MM-dd"), "was: " + result);
        verify(catalogServiceClient, never()).searchTrains(anyString(), anyString(), anyString());
    }

    @Test
    void pastTravelDateIsRejected() {
        toolCallerContext.setIntent(AiIntent.TRAIN_SEARCH);

        String result = tools.searchTrainSchedules("NDLS", "BCT",
                java.time.LocalDate.now().minusDays(3).toString());

        assertTrue(result.contains("cannot be in the past"), "was: " + result);
        verify(catalogServiceClient, never()).searchTrains(anyString(), anyString(), anyString());
    }

    @Test
    void malformedPnrIsRejectedBeforeTheOwnershipCheck() {
        toolCallerContext.setIntent(AiIntent.BOOKING_PNR);
        toolCallerContext.setCaller("user-1");

        String result = tools.checkPnrStatus("12345");

        assertTrue(result.contains("10 digits"), "was: " + result);
        verify(bookingServiceClient, never()).getPnrStatus(anyString(), anyString());
    }

    @Test
    void unknownTravelClassIsRejected() {
        toolCallerContext.setIntent(AiIntent.TRAIN_SEARCH);

        String result = tools.checkSeatAvailability("train-1",
                java.time.LocalDate.now().plusDays(5).toString(), "4A");

        assertTrue(result.contains("not a recognised travel class"), "was: " + result);
        verify(catalogServiceClient, never()).getAvailability(anyString(), anyString(), anyString());
    }

    @Test
    void emptyScheduleResultDistinguishesNoTrainsFromUpstreamFailure() {
        toolCallerContext.setIntent(AiIntent.TRAIN_SEARCH);
        String tomorrow = java.time.LocalDate.now().plusDays(1).toString();

        when(catalogServiceClient.searchTrains("ADI", "MMCT", tomorrow))
                .thenReturn(java.util.Optional.of(java.util.List.of()));
        String emptyResult = tools.searchTrainSchedules("ADI", "MMCT", tomorrow);
        assertTrue(emptyResult.contains("No trains are currently available"), "was: " + emptyResult);

        when(catalogServiceClient.searchTrains("ADI", "BCT", tomorrow))
                .thenReturn(java.util.Optional.empty());
        String downResult = tools.searchTrainSchedules("ADI", "BCT", tomorrow);
        assertTrue(downResult.contains("temporarily unavailable"), "was: " + downResult);
    }

    @Test
    void anonymousCallerCannotFetchMyBookings() {
        toolCallerContext.setIntent(AiIntent.BOOKING_PNR);

        String result = tools.getMyBookings();

        assertTrue(result.contains("signed-in passenger"), "was: " + result);
        verify(bookingServiceClient, never()).getJourneysForUser(anyString(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt());
    }
}
