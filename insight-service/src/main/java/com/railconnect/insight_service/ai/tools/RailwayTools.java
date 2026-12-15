package com.railconnect.insight_service.ai.tools;

import com.railconnect.insight_service.ai.policy.AiInputBounds;
import com.railconnect.insight_service.ai.policy.AiIntent;
import com.railconnect.insight_service.ai.policy.AiToolPolicy;
import com.railconnect.insight_service.ai.policy.AiTurnBudget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Spring AI tools exposed to the AI Concierge {@code ChatClient}. Each tool calls the real
 * RailConnect domain services (train-catalog-service, booking-service) so the LLM reasons
 * over live data instead of fabricating it. Tools are read-only and never mutate state.
 * <p>
 * Every tool re-checks the turn's intent against {@link AiToolPolicy} before performing I/O, so a
 * prompt that names an unattached tool is refused rather than executed.
 */
@Component
public class RailwayTools {

    private static final Logger log = LoggerFactory.getLogger(RailwayTools.class);

    /** Returned when a tool is invoked outside its intent's allowlist. */
    static final String NOT_PERMITTED =
            "That action is not available for this request. I can help with train schedules, seat "
                    + "availability, station information, or your own booking status.";

    /** Returned when the turn has used up its tool-step budget. */
    static final String BUDGET_EXHAUSTED =
            "I've reached the limit of lookups for this request. Please narrow your question and try again.";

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
        if (!permitted("searchTrainSchedules")) {
            return NOT_PERMITTED;
        }
        // The model supplies these values, so they are untrusted input and are validated before
        // any outbound call rather than being passed through to the catalog service.
        String invalid = firstProblem(
                AiInputBounds.validateStationCode(origin),
                AiInputBounds.validateStationCode(destination),
                AiInputBounds.validateTravelDate(travelDate));
        if (invalid != null) {
            return invalid;
        }
        if (!consumeBudget()) {
            return BUDGET_EXHAUSTED;
        }
        toolInvocationTracker.record("searchTrainSchedules");
        String normOrigin = origin.trim().toUpperCase(Locale.ROOT);
        String normDest = destination.trim().toUpperCase(Locale.ROOT);
        String normDate = travelDate.trim();
        var result = catalogServiceClient.searchTrains(normOrigin, normDest, normDate);
        if (result.isEmpty()) {
            return "Train schedule data is temporarily unavailable. Please try again shortly.";
        }
        var trains = result.get();
        if (trains.isEmpty()) {
            return "No trains are currently available from %s to %s on %s."
                    .formatted(normOrigin, normDest, normDate);
        }
        return trains.stream()
                .limit(AiInputBounds.MAX_RESULTS)
                .map(RailwayTools::formatTrainSearchResult)
                .collect(Collectors.joining("; "));
    }

    private static String formatTrainSearchResult(CatalogServiceClient.TrainSearchResult t) {
        String base = "%s %s (%s -> %s, Dep %s, Arr %s, %d min)".formatted(
                t.trainNumber(), t.trainName(), t.originStationCode(), t.destinationStationCode(),
                t.departureTime(), t.arrivalTime(), t.durationMinutes());
        if (t.classAvailabilities() == null || t.classAvailabilities().isEmpty()) {
            return base;
        }
        String classes = t.classAvailabilities().stream()
                .map(a -> "%s:%s(%d)".formatted(a.travelClass(), a.status(), n(a.availableCount())))
                .collect(Collectors.joining(", "));
        return base + " [" + classes + "]";
    }

    @Tool(description = "Check real seat availability and class status for a train on a travel date")
    public String checkSeatAvailability(String trainId, String travelDate, String travelClass) {
        if (!permitted("checkSeatAvailability")) {
            return NOT_PERMITTED;
        }
        String invalid = firstProblem(
                trainId == null || trainId.isBlank() ? "A train identifier is required." : null,
                AiInputBounds.validateTravelDate(travelDate),
                AiInputBounds.validateTravelClass(travelClass));
        if (invalid != null) {
            return invalid;
        }
        if (!consumeBudget()) {
            return BUDGET_EXHAUSTED;
        }
        toolInvocationTracker.record("checkSeatAvailability");
        return catalogServiceClient.getAvailability(trainId.trim(), travelDate.trim(),
                        travelClass.trim().toUpperCase(Locale.ROOT))
                .map(a -> "Train %s class %s status=%s (available=%d, RAC=%d, waitlist=%d)".formatted(
                        a.trainId(), a.travelClass(), a.status(), n(a.availableCount()), n(a.racCount()), n(a.waitlistCount())))
                .orElse("Live seat availability could not be retrieved for this train/class right now.");
    }

    @Tool(description = "Look up the live PNR status and booking details for a 10-digit PNR number")
    public String checkPnrStatus(String pnr) {
        if (!permitted("checkPnrStatus")) {
            return NOT_PERMITTED;
        }
        // Validate shape before the ownership check so a malformed PNR never reaches booking-service.
        String invalid = AiInputBounds.validatePnr(pnr);
        if (invalid != null) {
            return invalid;
        }
        // A PNR must never be sufficient on its own to reveal private booking data. The lookup is
        // attributed to the authenticated caller, and anonymous turns are refused outright rather
        // than falling through to an unauthenticated booking-service read.
        String caller = toolCallerContext.getCaller();
        if (caller == null || caller.isBlank()) {
            return "PNR details are only available for a signed-in passenger. Please sign in and try again.";
        }
        if (!consumeBudget()) {
            return BUDGET_EXHAUSTED;
        }
        toolInvocationTracker.record("checkPnrStatus");
        return bookingServiceClient.getPnrStatus(pnr.trim(), caller)
                .map(p -> "PNR %s: %s (%s) %s -> %s on %s, class %s, status=%s, fare=%s".formatted(
                        p.pnr(), p.trainNumber(), p.trainName(), p.originStationCode(), p.destinationStationCode(),
                        p.travelDate(), p.travelClass(), p.bookingStatus(), p.totalFare()))
                .orElse("No booking was found for that PNR, or it does not belong to you.");
    }

    @Tool(description = "Get real station details (name, city, zone) for a station code")
    public String getStationDetails(String stationCode) {
        if (!permitted("getStationDetails")) {
            return NOT_PERMITTED;
        }
        String invalid = AiInputBounds.validateStationCode(stationCode);
        if (invalid != null) {
            return invalid;
        }
        if (!consumeBudget()) {
            return BUDGET_EXHAUSTED;
        }
        toolInvocationTracker.record("getStationDetails");
        return catalogServiceClient.getStation(stationCode.trim().toUpperCase(Locale.ROOT))
                .map(s -> "%s - %s, %s, %s Zone".formatted(s.code(), s.name(), s.city(), s.zone()))
                .orElse("No station information is available for code '" + stationCode + "'.");
    }

    @Tool(description = "Find railway station codes and names for a city name (e.g. Mumbai, Ahmedabad, Delhi)")
    public String searchStationsByCity(String city) {
        if (!permitted("searchStationsByCity")) {
            return NOT_PERMITTED;
        }
        if (city == null || city.isBlank() || city.trim().length() > 60) {
            return "A valid city name is required.";
        }
        if (!consumeBudget()) {
            return BUDGET_EXHAUSTED;
        }
        toolInvocationTracker.record("searchStationsByCity");
        var result = catalogServiceClient.searchStationsByCity(city.trim());
        if (result.isEmpty()) {
            return "Station lookup is temporarily unavailable. Please try again shortly.";
        }
        var stations = result.get();
        if (stations.isEmpty()) {
            return "No stations found for city '" + city.trim() + "'.";
        }
        return stations.stream()
                .limit(AiInputBounds.MAX_RESULTS)
                .map(s -> "%s (%s, %s)".formatted(s.code(), s.name(), s.city()))
                .collect(Collectors.joining("; "));
    }

    @Tool(description = "List the signed-in passenger's own bookings and upcoming trips")
    public String getMyBookings() {
        if (!permitted("getMyBookings")) {
            return NOT_PERMITTED;
        }
        String caller = toolCallerContext.getCaller();
        if (caller == null || caller.isBlank()) {
            return "Booking details are only available for a signed-in passenger. Please sign in and try again.";
        }
        if (!consumeBudget()) {
            return BUDGET_EXHAUSTED;
        }
        toolInvocationTracker.record("getMyBookings");
        var result = bookingServiceClient.getJourneysForUser(caller, 0, 10);
        if (result.isEmpty()) {
            return "Booking service is temporarily unavailable. Please try again shortly.";
        }
        var bookings = result.get();
        if (bookings.isEmpty()) {
            return "You currently have no bookings.";
        }
        return bookings.stream()
                .limit(AiInputBounds.MAX_RESULTS)
                .map(b -> "Booking %s: %s (%s) %s -> %s on %s, class %s, status=%s".formatted(
                        b.id(), b.trainNumber(), b.trainName(), b.originStationCode(),
                        b.destinationStationCode(), b.travelDate(), b.travelClass(), b.status()))
                .collect(Collectors.joining("; "));
    }

    /**
     * Defence in depth: the intent allowlist decides which tools are attached, but a crafted prompt
     * could still name an unattached tool. Each tool re-checks the turn's intent before any I/O, so
     * an invocation outside the allowlist is refused rather than executed.
     */
    private boolean permitted(String toolName) {
        AiIntent intent = toolCallerContext.getIntent();
        boolean allowed = AiToolPolicy.isToolAllowedFor(intent, toolName);
        if (!allowed) {
            log.warn("Refusing AI tool '{}' for intent {}: not permitted by the tool allowlist.", toolName, intent);
        }
        return allowed;
    }

    /**
     * Charges one step against the turn's budget. This is the interception point for the per-turn
     * bound: Spring AI's tool-calling loop invokes these methods, so counting here caps the number
     * of tool executions without needing a custom advisor.
     *
     * @return true when the tool may proceed, false when the turn's step budget is exhausted.
     */
    private boolean consumeBudget() {
        AiTurnBudget budget = toolCallerContext.getBudget();
        if (budget == null) {
            return true;
        }
        if (!budget.recordStep()) {
            log.warn("Refusing AI tool call: {}", budget.exhaustedReason());
            return false;
        }
        return true;
    }

    /** @return the first non-null problem, or null when every argument is valid. */
    private static String firstProblem(String... problems) {
        for (String problem : problems) {
            if (problem != null) {
                return problem;
            }
        }
        return null;
    }

    /** Tool names invoked during the most recent prompt, for API responses/observability. */
    public List<String> drainInvokedTools() {
        return toolInvocationTracker.drain();
    }

    private static int n(Integer value) {
        return value != null ? value : 0;
    }
}
