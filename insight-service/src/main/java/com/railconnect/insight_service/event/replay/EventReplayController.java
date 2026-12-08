package com.railconnect.insight_service.event.replay;

import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.context.UserContext;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.insight_service.event.outbox.OutboxEventRepository;
import com.railconnect.insight_service.event.outbox.OutboxStatus;
import jakarta.validation.constraints.NotBlank;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Operator-only replay and inspection of failed outbox events.
 * <p>
 * Replay republishes historical events, so every endpoint here is restricted to ADMIN and OPERATOR
 * and the requester is taken from the authenticated principal — never from the request body, which a
 * caller could forge to misattribute an action in the audit trail.
 */
@RestController
@RequestMapping("/api/v1/events")
public class EventReplayController {

    private static final Logger log = LoggerFactory.getLogger(EventReplayController.class);

    private final EventReplayService replayService;
    private final OutboxEventRepository outboxRepository;

    public EventReplayController(EventReplayService replayService, OutboxEventRepository outboxRepository) {
        this.replayService = replayService;
        this.outboxRepository = outboxRepository;
    }

    /**
     * Operational summary of the outbox backlog: how much is pending and how much has terminally
     * failed. Read-only and safe for dashboards.
     */
    @GetMapping("/outbox/summary")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<OutboxSummary>> getOutboxSummary() {
        OutboxSummary summary = new OutboxSummary(
                outboxRepository.countByStatus(OutboxStatus.PENDING),
                outboxRepository.countByStatus(OutboxStatus.IN_PROGRESS),
                outboxRepository.countByStatus(OutboxStatus.PUBLISHED),
                outboxRepository.countByStatus(OutboxStatus.FAILED));
        return ResponseEntity.ok(ApiResponse.success(summary, "Outbox summary", CorrelationContext.getCorrelationId()));
    }

    /** Failed events, newest first, so an operator can decide what to replay. */
    @GetMapping("/outbox/failures")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<List<FailedEventView>>> getFailures(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {

        int boundedSize = Math.max(1, Math.min(200, size));
        List<FailedEventView> failures = outboxRepository
                .findByStatusOrderByCreatedAtDesc(OutboxStatus.FAILED, PageRequest.of(Math.max(0, page), boundedSize))
                .stream()
                .map(row -> new FailedEventView(row.getId(), row.getTopic(), row.getEventType(),
                        row.getAggregateId(), row.getAttempts(), row.getLastError(), row.getCreatedAt()))
                .toList();
        return ResponseEntity.ok(ApiResponse.success(failures, "Failed events", CorrelationContext.getCorrelationId()));
    }

    /** Replay history, so an operator action that re-sent production events is auditable. */
    @GetMapping("/replays")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<List<ReplayJobView>>> getReplayHistory(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {

        int boundedSize = Math.max(1, Math.min(200, size));
        List<ReplayJobView> jobs = replayService.history(PageRequest.of(Math.max(0, page), boundedSize)).stream()
                .map(job -> new ReplayJobView(job.getId(), job.getRequestedBy(), job.getScope().name(),
                        job.getScopeValue(), job.getStatus().name(), job.getEventsMatched(),
                        job.getEventsReplayed(), job.getErrorMessage(), job.getStartedAt(), job.getCompletedAt()))
                .toList();
        return ResponseEntity.ok(ApiResponse.success(jobs, "Replay history", CorrelationContext.getCorrelationId()));
    }

    /**
     * Replays failed events.
     * <p>
     * The requesting operator comes from the authenticated principal, not the request body: a
     * client-supplied value could be forged to misattribute the action in the audit trail.
     */
    @PostMapping("/replays")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<EventReplayService.ReplayResult>> replay(
            @jakarta.validation.Valid @RequestBody ReplayRequest request) {

        String requestedBy = UserContext.getUserId();
        if (requestedBy == null || requestedBy.isBlank()) {
            // Should be unreachable behind @RequireRoles, but failing closed is cheaper than
            // recording an unattributable replay.
            log.warn("Rejecting replay request: no authenticated operator on the request.");
            return ResponseEntity.status(403).body(ApiResponse.error("FORBIDDEN",
                    "A replay must be attributed to an authenticated operator.", CorrelationContext.getCorrelationId()));
        }

        EventReplayService.ReplayScope scope;
        try {
            scope = EventReplayService.ReplayScope.valueOf(request.scope().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_SCOPE",
                    "scope must be one of FAILURE, TOPIC or WINDOW.", CorrelationContext.getCorrelationId()));
        }

        EventReplayService.ReplayResult result = replayService.replay(
                requestedBy, scope, request.scopeValue(), request.from(), request.to(), request.limit());

        return ResponseEntity.ok(ApiResponse.success(result, "Replay completed", CorrelationContext.getCorrelationId()));
    }

    /** Read-only outbox backlog counts. */
    public record OutboxSummary(long pending, long inProgress, long published, long failed) {
    }

    /** A failed outbox event as shown to an operator. */
    public record FailedEventView(String id, String topic, String eventType, String aggregateId,
                                  int attempts, String lastError, Instant createdAt) {
    }

    /** A replay job as shown to an operator. */
    public record ReplayJobView(String id, String requestedBy, String scope, String scopeValue,
                                String status, int eventsMatched, int eventsReplayed,
                                String errorMessage, Instant startedAt, Instant completedAt) {
    }

    /**
     * Replay request. Deliberately carries no operator identity: that is taken from the
     * authenticated principal so it cannot be forged.
     */
    public record ReplayRequest(@NotBlank String scope, String scopeValue,
                                Instant from, Instant to, Integer limit) {
    }
}
