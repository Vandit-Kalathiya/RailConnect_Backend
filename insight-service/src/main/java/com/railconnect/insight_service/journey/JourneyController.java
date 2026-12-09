package com.railconnect.insight_service.journey;

import com.railconnect.common.annotation.RequireAuthenticated;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.context.UserContext;
import com.railconnect.common.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Journey context endpoints (T15 / Notion Feature 03).
 * <p>
 * Every endpoint is {@code @RequireAuthenticated} and resolves the caller from {@link UserContext} —
 * never from a request parameter. A caller-supplied identity could be forged to read another
 * passenger's journey, so the principal is the only acceptable source.
 * <p>
 * Mounted under {@code /api/v1/ai/journeys} rather than {@code /api/v1/journeys} to avoid colliding
 * with a prefix that may be routed elsewhere; {@code /api/v1/ai/**} already routes to this service.
 */
@RestController
@RequestMapping("/api/v1/ai/journeys")
public class JourneyController {

    private final JourneyContextService journeyContextService;

    public JourneyController(JourneyContextService journeyContextService) {
        this.journeyContextService = journeyContextService;
    }

    /** The caller's journeys, or a structured ambiguity listing when several are active. */
    @GetMapping
    @RequireAuthenticated
    public ResponseEntity<ApiResponse<JourneyResolutionView>> getMyJourneys() {
        String caller = UserContext.getUserId();
        JourneyContextService.Resolution resolution = journeyContextService.resolveJourney(caller, null);
        return respond(resolution);
    }

    /** The context for one journey the caller owns. */
    @GetMapping("/{journeyId}/context")
    @RequireAuthenticated
    public ResponseEntity<ApiResponse<JourneyResolutionView>> getJourneyContext(
            @PathVariable String journeyId) {
        String caller = UserContext.getUserId();
        JourneyContextService.Resolution resolution = journeyContextService.resolveJourney(caller, journeyId);
        return respond(resolution);
    }

    /**
     * Maps a resolution to a response.
     * <p>
     * A denied or not-found journey returns 404 rather than 403: telling a caller "forbidden" would
     * confirm that the booking exists, which is exactly what an ownership check should not disclose.
     */
    private ResponseEntity<ApiResponse<JourneyResolutionView>> respond(
            JourneyContextService.Resolution resolution) {

        String correlationId = CorrelationContext.getCorrelationId();
        JourneyResolutionView view = new JourneyResolutionView(
                resolution.status().name(),
                resolution.context(),
                resolution.options(),
                resolution.message());

        return switch (resolution.status()) {
            case FOUND, AMBIGUOUS -> ResponseEntity.ok(ApiResponse.success(view,
                    resolution.message() != null ? resolution.message() : "Journey resolved", correlationId));
            case NOT_FOUND -> ResponseEntity.status(404).body(ApiResponse.error("JOURNEY_NOT_FOUND",
                    resolution.message(), correlationId));
            case DENIED -> ResponseEntity.status(401).body(ApiResponse.error("UNAUTHENTICATED",
                    resolution.message(), correlationId));
            case UNAVAILABLE -> ResponseEntity.status(503).body(ApiResponse.error("JOURNEY_SOURCE_UNAVAILABLE",
                    resolution.message(), correlationId));
        };
    }

    /**
     * The resolution as returned to a client.
     * <p>
     * {@code context} is the assembled journey facts and deliberately contains no PNR or fare.
     */
    public record JourneyResolutionView(String status, JourneyContext context,
                                        List<JourneyContextService.JourneyOption> options, String message) {
    }
}
