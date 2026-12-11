package com.railconnect.insight_service.alternative;

import com.railconnect.common.annotation.RequireAuthenticated;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.context.UserContext;
import com.railconnect.common.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Alternative journey endpoints (T19 / Notion Feature 04).
 * <p>
 * Read-only by design. The engine retrieves and ranks real quotes; it never books. Whether assisted
 * rebooking is offered at all is a separate decision gated on booking-service actually supporting it
 * (see {@link RebookingHandoffService}), and that gate resolved to handoff mode.
 */
@RestController
@RequestMapping("/api/v1/ai/journeys")
public class AlternativeController {

    private final AlternativeSearchService searchService;
    private final RebookingHandoffService handoffService;

    public AlternativeController(AlternativeSearchService searchService,
                                 RebookingHandoffService handoffService) {
        this.searchService = searchService;
        this.handoffService = handoffService;
    }

    /**
     * Alternatives for a route and date.
     * <p>
     * Returns 503 when the search could not be performed, so a caller can tell "try again" apart from
     * "there are none".
     */
    @GetMapping("/alternatives")
    @RequireAuthenticated
    public ResponseEntity<ApiResponse<AlternativeSearchService.AlternativeSearchResult>> alternatives(
            @RequestParam String origin,
            @RequestParam String destination,
            @RequestParam String travelDate,
            @RequestParam(required = false) String travelClass,
            @RequestParam(required = false) String excludeTrain,
            @RequestParam(required = false) String originalArrival) {

        Instant arrival = originalArrival != null ? Instant.parse(originalArrival) : null;
        // The caller's accessibility profile is applied as a hard filter, so an option they cannot
        // physically use is withheld rather than offered.
        AlternativeSearchService.AlternativeSearchResult result = searchService.search(
                origin, destination, travelDate, travelClass, excludeTrain, arrival,
                UserContext.getUserId());

        String correlationId = CorrelationContext.getCorrelationId();
        if (!result.available()) {
            return ResponseEntity.status(503).body(ApiResponse.error(
                    "ALTERNATIVES_UNAVAILABLE", result.message(), correlationId));
        }
        return ResponseEntity.ok(ApiResponse.success(result,
                result.message() != null ? result.message() : "Alternative journeys retrieved",
                correlationId));
    }

    /**
     * The handoff for a chosen alternative.
     * <p>
     * Returns a deep link into the existing booking flow with the verified train, date and class
     * pre-filled. The platform does not perform the rebooking itself: booking-service exposes no
     * exchange operation, so an assisted rebooking here would have to be simulated — and a
     * half-implemented rebooking that appears to succeed is worse than a link to the real flow.
     */
    @GetMapping("/rebooking-handoff")
    @RequireAuthenticated
    public ResponseEntity<ApiResponse<RebookingHandoffService.Handoff>> handoff(
            @RequestParam String trainNumber,
            @RequestParam String travelDate,
            @RequestParam(required = false) String travelClass,
            @RequestParam(required = false) String origin,
            @RequestParam(required = false) String destination) {

        var handoff = handoffService.buildHandoff(trainNumber, travelDate, travelClass, origin, destination);
        return ResponseEntity.ok(ApiResponse.success(handoff,
                "Rebooking handoff prepared", CorrelationContext.getCorrelationId()));
    }

    /** The available alternatives and whether the search succeeded. */
    public record AlternativesView(boolean available, List<AlternativeOption> options,
                                   String message, Instant asOf) {
    }
}
