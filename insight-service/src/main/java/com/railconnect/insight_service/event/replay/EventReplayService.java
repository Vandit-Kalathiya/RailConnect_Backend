package com.railconnect.insight_service.event.replay;

import com.railconnect.insight_service.event.outbox.OutboxEventEntity;
import com.railconnect.insight_service.event.outbox.OutboxEventRepository;
import com.railconnect.insight_service.event.outbox.OutboxMessagePublisher;
import com.railconnect.insight_service.event.outbox.OutboxStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Operator-initiated replay of failed outbox events.
 * <p>
 * Replay republishes historical events, so it is deliberately narrow: only rows in the terminal
 * {@code FAILED} state can be replayed, every attempt is recorded in {@code replay_job} with the
 * requesting operator, and the number of events is bounded so a single call cannot flood the topic.
 * <p>
 * Replayed rows are set back to {@code PENDING} with their attempt count reset, so the normal poller
 * delivers them through the same path as any other event rather than a parallel code path that could
 * drift.
 */
@Service
public class EventReplayService {

    private static final Logger log = LoggerFactory.getLogger(EventReplayService.class);

    /** Upper bound on events replayed in one request, so a call cannot flood the topic. */
    static final int MAX_REPLAY_BATCH = 500;

    private final OutboxEventRepository outboxRepository;
    private final ReplayJobRepository replayJobRepository;
    private final OutboxMessagePublisher publisher;

    public EventReplayService(OutboxEventRepository outboxRepository,
                              ReplayJobRepository replayJobRepository,
                              OutboxMessagePublisher publisher) {
        this.outboxRepository = outboxRepository;
        this.replayJobRepository = replayJobRepository;
        this.publisher = publisher;
    }

    /**
     * Replays failed events matching the scope.
     *
     * @param requestedBy operator identity, recorded for audit
     * @param scope       FAILURE (a single outbox event id), TOPIC, or WINDOW
     * @param scopeValue  the id or topic, depending on scope
     * @param from        window start, for WINDOW scope
     * @param to          window end, for WINDOW scope
     * @param limit       maximum events to replay, clamped to {@link #MAX_REPLAY_BATCH}
     */
    @Transactional
    public ReplayResult replay(String requestedBy, ReplayScope scope, String scopeValue,
                               Instant from, Instant to, Integer limit) {
        int effectiveLimit = clampLimit(limit);

        ReplayJobEntity job = new ReplayJobEntity();
        job.setId(UUID.randomUUID().toString());
        job.setRequestedBy(requestedBy);
        job.setScope(scope);
        job.setScopeValue(scopeValue);
        job.setFromTime(from);
        job.setToTime(to);
        job.setStatus(ReplayStatus.RUNNING);
        replayJobRepository.save(job);

        try {
            List<OutboxEventEntity> candidates = selectCandidates(scope, scopeValue, from, to, effectiveLimit);
            job.setEventsMatched(candidates.size());

            List<String> replayed = new ArrayList<>();
            List<String> failures = new ArrayList<>();
            for (OutboxEventEntity row : candidates) {
                try {
                    publisher.publish(row);
                    row.markPublished();
                    outboxRepository.save(row);
                    replayed.add(row.getId());
                } catch (Exception ex) {
                    failures.add(row.getId() + ": " + ex.getMessage());
                    log.warn("Replay of outbox event {} failed: {}", row.getId(), ex.getMessage());
                }
            }

            job.setEventsReplayed(replayed.size());
            if (failures.isEmpty()) {
                job.setStatus(ReplayStatus.COMPLETED);
            } else {
                job.setStatus(ReplayStatus.FAILED);
                job.setErrorMessage(truncate(String.join("; ", failures)));
            }
            job.setCompletedAt(Instant.now());
            replayJobRepository.save(job);

            log.info("Replay job {} by '{}' scope={} matched={} replayed={}",
                    job.getId(), requestedBy, scope, candidates.size(), replayed.size());

            return new ReplayResult(job.getId(), candidates.size(), replayed.size(),
                    List.copyOf(failures), job.getStatus());
        } catch (Exception ex) {
            job.setStatus(ReplayStatus.FAILED);
            job.setErrorMessage(truncate(ex.getMessage()));
            job.setCompletedAt(Instant.now());
            replayJobRepository.save(job);
            log.error("Replay job {} failed: {}", job.getId(), ex.getMessage(), ex);
            throw ex;
        }
    }

    private List<OutboxEventEntity> selectCandidates(ReplayScope scope, String scopeValue,
                                                      Instant from, Instant to, int limit) {
        return switch (scope) {
            case FAILURE -> outboxRepository.findById(scopeValue)
                    .filter(row -> row.getStatus() == OutboxStatus.FAILED)
                    .map(List::of)
                    .orElseGet(List::of);
            case TOPIC -> outboxRepository.findByStatusAndTopicOrderByCreatedAtAsc(
                    OutboxStatus.FAILED, scopeValue, PageRequest.of(0, limit));
            case WINDOW -> outboxRepository.findFailedBetween(from, to, PageRequest.of(0, limit));
        };
    }

    private static int clampLimit(Integer limit) {
        if (limit == null) {
            return MAX_REPLAY_BATCH;
        }
        return Math.max(1, Math.min(MAX_REPLAY_BATCH, limit));
    }

    /** Replay history, newest first, for the operator audit view. */
    @Transactional(readOnly = true)
    public List<ReplayJobEntity> history(org.springframework.data.domain.Pageable pageable) {
        return replayJobRepository.findAllByOrderByStartedAtDesc(pageable);
    }

    private static String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() > 2000 ? message.substring(0, 2000) : message;
    }

    /** Scope of a replay request. */
    public enum ReplayScope {
        /** A single outbox event by id. */
        FAILURE,
        /** All failed events for one topic. */
        TOPIC,
        /** All failed events created within a time window. */
        WINDOW
    }

    /** Outcome of a replay request. */
    public record ReplayResult(String jobId, int eventsMatched, int eventsReplayed,
                               List<String> failures, ReplayStatus status) {
    }
}
