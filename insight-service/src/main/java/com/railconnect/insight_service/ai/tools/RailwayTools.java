package com.railconnect.insight_service.ai.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Spring AI tools exposed to the AI Concierge {@code ChatClient}. Each tool calls the real
 * RailConnect domain services (train-catalog-service, booking-service) so the LLM reasons
 * over live data instead of fabricating it. Tools are read-only and never mutate state.
 */
@Component
public class RailwayTools {

    private final CatalogServiceClient catalogServiceClient;
    private final BookingServiceClient bookingServiceClient;
    private final ToolInvocationTracker toolInvocationTracker;
    private final ToolCallerContext toolCallerContext;

    public RailwayTools(CatalogServiceClient catalogServiceClient,
                         BookingServiceClient bookingServiceClient,
                         ToolInvocationTracker toolInvocationTracker,
                         ToolCallerContext toolCallerContext) {
        this.catalogServiceClient = catalogServiceClient;
        this.bookingServiceClient = bookingServiceClient;
        this.toolInvocationTracker = toolInvocationTracker;
        this.toolCallerContext = toolCallerContext;
    }

    @Tool(description = "Search real train schedules between an origin and destination station code for a given travel date (yyyy-MM-dd)")
    public String searchTrainSchedules(String origin, String destination, String travelDate) {
        toolInvocationTracker.record("searchTrainSchedules");
        return catalogServiceClient.searchTrains(origin, destination, travelDate)
                .filter(trains -> !trains.isEmpty())
                .map(trains -> trains.stream()
                        .map(t -> "%s %s (%s -> %s, Dep %s, Arr %s, %d min)".formatted(
                                t.trainNumber(), t.trainName(), t.originStationCode(), t.destinationStationCode(),
                                t.departureTime(), t.arrivalTime(), t.durationMinutes()))
                        .collect(Collectors.joining("; ")))
                .orElse("No live schedule data was found for this route on the given date.");
    }

    @Tool(description = "Check real seat availability and class status for a train on a travel date")
    public String checkSeatAvailability(String trainId, String travelDate, String travelClass) {
        toolInvocationTracker.record("checkSeatAvailability");
        return catalogServiceClient.getAvailability(trainId, travelDate, travelClass)
                .map(a -> "Train %s class %s status=%s (available=%d, RAC=%d, waitlist=%d)".formatted(
                        a.trainId(), a.travelClass(), a.status(), n(a.availableCount()), n(a.racCount()), n(a.waitlistCount())))
                .orElse("Live seat availability could not be retrieved for this train/class right now.");
    }

    @Tool(description = "Look up the live PNR status and booking details for a 10-digit PNR number")
    public String checkPnrStatus(String pnr) {
        toolInvocationTracker.record("checkPnrStatus");
        // A PNR must never be sufficient on its own to reveal private booking data. The lookup is
        // attributed to the authenticated caller, and anonymous turns are refused outright rather
        // than falling through to an unauthenticated booking-service read.
        String caller = toolCallerContext.getCaller();
        if (caller == null || caller.isBlank()) {
            return "PNR details are only available for a signed-in passenger. Please sign in and try again.";
        }
        return bookingServiceClient.getPnrStatus(pnr, caller)
                .map(p -> "PNR %s: %s (%s) %s -> %s on %s, class %s, status=%s, fare=%s".formatted(
                        p.pnr(), p.trainNumber(), p.trainName(), p.originStationCode(), p.destinationStationCode(),
                        p.travelDate(), p.travelClass(), p.bookingStatus(), p.totalFare()))
                .orElse("No booking was found for that PNR, or it does not belong to you.");
    }

    @Tool(description = "Get real station details (name, city, zone) for a station code")
    public String getStationDetails(String stationCode) {
        toolInvocationTracker.record("getStationDetails");
        return catalogServiceClient.getStation(stationCode)
                .map(s -> "%s - %s, %s, %s Zone".formatted(s.code(), s.name(), s.city(), s.zone()))
                .orElse("No station information is available for code '" + stationCode + "'.");
    }

    /** Tool names invoked during the most recent prompt, for API responses/observability. */
    public List<String> drainInvokedTools() {
        return toolInvocationTracker.drain();
    }

    private static int n(Integer value) {
        return value != null ? value : 0;
    }
}
