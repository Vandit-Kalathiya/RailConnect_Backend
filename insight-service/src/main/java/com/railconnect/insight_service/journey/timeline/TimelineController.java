package com.railconnect.insight_service.journey.timeline;

import com.railconnect.common.annotation.RequireAuthenticated;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.context.UserContext;
import com.railconnect.common.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Journey timeline endpoints (T16 / Notion Feature 12).
 * <p>
 * Owner-only. The caller comes from {@link UserContext}, never from a parameter, and a journey whose
 * recorded owner differs returns 404 rather than 403 — telling a caller "forbidden" would confirm
 * the journey exists, which is exactly what an ownership check must not disclose.
 */
@RestController
@RequestMapping("/api/v1/ai/journeys")
public class TimelineController {

    private final TimelineProjector projector;

    public TimelineController(TimelineProjector projector) {
        this.projector = projector;
    }

    /**
     * The timeline for a journey the caller owns.
     *
     * @param sinceVersion when supplied, only milestones at or beyond this version are returned, so a
     *                     client can poll incrementally instead of refetching the whole timeline
     */
    @GetMapping("/{journeyId}/timeline")
    @RequireAuthenticated
    public ResponseEntity<ApiResponse<TimelineView>> getTimeline(
            @PathVariable String journeyId,
            @RequestParam(required = false) Long sinceVersion) {

        String caller = UserContext.getUserId();
        if (!isOwner(caller, journeyId)) {
            return ResponseEntity.status(404).body(ApiResponse.error("JOURNEY_NOT_FOUND",
                    "No journey with that reference was found for your account.",
                    CorrelationContext.getCorrelationId()));
        }

        long currentVersion = projector.currentVersion(journeyId);
        List<TimelineItemView> items = projector.getTimeline(journeyId).stream()
                .filter(item -> sinceVersion == null || item.getAggregateVersion() >= sinceVersion)
                .map(TimelineController::toView)
                .toList();

        return ResponseEntity.ok(ApiResponse.success(
                new TimelineView(journeyId, currentVersion, items),
                "Timeline retrieved", CorrelationContext.getCorrelationId()));
    }

    /**
     * Rebuilds a journey's timeline from source.
     * <p>
     * The projection is derived, so rebuilding is a supported operation rather than a repair. It
     * discards the current projection; the timeline repopulates as events are replayed.
     */
    @PostMapping("/{journeyId}/timeline/rebuild")
    @RequireAuthenticated
    public ResponseEntity<ApiResponse<TimelineView>> rebuild(@PathVariable String journeyId) {
        String caller = UserContext.getUserId();
        if (!isOwner(caller, journeyId)) {
            return ResponseEntity.status(404).body(ApiResponse.error("JOURNEY_NOT_FOUND",
                    "No journey with that reference was found for your account.",
                    CorrelationContext.getCorrelationId()));
        }

        projector.reset(journeyId);
        return ResponseEntity.ok(ApiResponse.success(
                new TimelineView(journeyId, 0L, List.of()),
                "Timeline projection reset; it will repopulate as events are replayed",
                CorrelationContext.getCorrelationId()));
    }

    /**
     * @return true when the caller owns this journey's projection.
     *         A projection with no recorded owner is not readable by anyone: defaulting to "allow"
     *         would expose an unowned journey to every caller.
     */
    private boolean isOwner(String caller, String journeyId) {
        if (caller == null || caller.isBlank()) {
            return false;
        }
        return projector.ownerOf(journeyId)
                .map(owner -> owner.equals(caller))
                .orElse(false);
    }

    private static TimelineItemView toView(TimelineItemEntity item) {
        return new TimelineItemView(
                item.getMilestone().name(),
                item.getTimeKind().name(),
                item.getOccurredAt(),
                item.getStationCode(),
                item.getPlatform(),
                item.getDescription(),
                item.getSource(),
                item.getSourceAsOf(),
                item.getAggregateVersion());
    }

    /** A journey's timeline plus the version a client can poll from. */
    public record TimelineView(String journeyId, long currentVersion, List<TimelineItemView> items) {
    }

    /** One milestone as returned to a client. Times are UTC; IST presentation is a client concern. */
    public record TimelineItemView(String milestone, String timeKind, Instant occurredAt,
                                   String stationCode, String platform, String description,
                                   String source, Instant sourceAsOf, long version) {
    }
}
