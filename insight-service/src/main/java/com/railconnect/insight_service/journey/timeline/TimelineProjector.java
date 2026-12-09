package com.railconnect.insight_service.journey.timeline;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Projects journey milestones from an event stream (T16 / Notion Feature 12).
 * <p>
 * The projection is <b>rebuildable</b>: it is derived entirely from source events, so it can be
 * discarded and reconstructed. That property is what makes it safe to treat as a cache of the event
 * stream rather than a second source of truth.
 * <p>
 * Two guards make it correct under at-least-once, unordered delivery:
 * <ul>
 *   <li><b>Version ordering.</b> An event whose {@code aggregateVersion} is not newer than what has
 *       been applied is ignored, so a late-arriving older event cannot regress a milestone.</li>
 *   <li><b>Milestone uniqueness.</b> One row per (journey, milestone), so redelivery updates the
 *       existing row instead of appending a duplicate the user would see twice.</li>
 * </ul>
 */
@Service
public class TimelineProjector {

    private static final Logger log = LoggerFactory.getLogger(TimelineProjector.class);

    private final TimelineItemRepository itemRepository;
    private final TimelineCursorRepository cursorRepository;
    private final Clock clock;

    public TimelineProjector(TimelineItemRepository itemRepository,
                             TimelineCursorRepository cursorRepository,
                             Clock clock) {
        this.itemRepository = itemRepository;
        this.cursorRepository = cursorRepository;
        this.clock = clock;
    }

    /**
     * Applies one timeline event to the projection.
     *
     * @return true when the projection changed, false when the event was a duplicate or older than
     *         what has already been applied
     */
    @Transactional
    public boolean apply(TimelineEvent event) {
        if (event == null || event.journeyId() == null || event.milestone() == null) {
            return false;
        }

        Instant now = clock.instant();
        TimelineCursorEntity cursor = cursorRepository.findById(event.journeyId())
                .orElseGet(() -> new TimelineCursorEntity(event.journeyId(), event.userId()));

        // An event at or below the applied version carries nothing new. Comparing the version first
        // avoids reading the whole projection for every event.
        if (event.aggregateVersion() < cursor.getAggregateVersion()) {
            log.debug("Ignoring out-of-order timeline event for journey {} (event version {}, applied {})",
                    event.journeyId(), event.aggregateVersion(), cursor.getAggregateVersion());
            return false;
        }
        // The same event redelivered at the same version is also a no-op.
        if (event.aggregateVersion() == cursor.getAggregateVersion()
                && event.eventId() != null
                && event.eventId().equals(cursor.getLastEventId())) {
            log.debug("Ignoring duplicate timeline event {} for journey {}", event.eventId(), event.journeyId());
            return false;
        }

        TimelineItemEntity item = itemRepository
                .findByJourneyIdAndMilestone(event.journeyId(), event.milestone())
                .orElseGet(() -> {
                    TimelineItemEntity fresh = new TimelineItemEntity();
                    fresh.setJourneyId(event.journeyId());
                    fresh.setUserId(event.userId());
                    fresh.setMilestone(event.milestone());
                    fresh.setCreatedAt(now);
                    // A brand-new row has no version yet; the guard below decides whether to fill it.
                    fresh.setAggregateVersion(Long.MIN_VALUE);
                    return fresh;
                });

        boolean changed = item.applyIfNewer(event.aggregateVersion(), event.timeKind(), event.occurredAt(),
                event.stationCode(), event.platform(), event.description(), event.source(),
                event.sourceAsOf(), now);

        if (changed) {
            if (item.getUserId() == null) {
                item.setUserId(event.userId());
            }
            itemRepository.save(item);

            cursor.setAggregateVersion(event.aggregateVersion());
            cursor.setLastEventId(event.eventId());
            cursor.setUserId(event.userId() != null ? event.userId() : cursor.getUserId());
            cursor.setUpdatedAt(now);
            cursorRepository.save(cursor);
        }
        return changed;
    }

    /** The ordered timeline for a journey. */
    @Transactional(readOnly = true)
    public List<TimelineItemEntity> getTimeline(String journeyId) {
        return itemRepository.findByJourneyIdOrderByOccurredAtAscMilestoneAsc(journeyId);
    }

    /** The version the projection has been advanced to, for incremental client fetches. */
    @Transactional(readOnly = true)
    public long currentVersion(String journeyId) {
        return cursorRepository.findById(journeyId)
                .map(TimelineCursorEntity::getAggregateVersion)
                .orElse(0L);
    }

    /** The owner recorded for a journey's projection, used for owner-scoped reads. */
    @Transactional(readOnly = true)
    public Optional<String> ownerOf(String journeyId) {
        return cursorRepository.findById(journeyId).map(TimelineCursorEntity::getUserId);
    }

    /**
     * Discards a journey's projection so it can be rebuilt.
     * <p>
     * Deletes the cursor as well as the items: leaving the cursor behind would make every replayed
     * event look stale, so the rebuild would silently produce an empty timeline.
     */
    @Transactional
    public void reset(String journeyId) {
        itemRepository.deleteByJourneyId(journeyId);
        cursorRepository.deleteById(journeyId);
        log.info("Timeline projection reset for journey {}", journeyId);
    }

    /**
     * One timeline event, as delivered by the consumer.
     *
     * @param eventId          the source event id, for duplicate detection
     * @param journeyId        the journey this belongs to
     * @param userId           the owning passenger
     * @param milestone        the milestone reached
     * @param timeKind         whether the time is scheduled, actual or estimated
     * @param occurredAt       the milestone time, in UTC
     * @param aggregateVersion monotonic ordering key; an event older than the applied version is ignored
     */
    public record TimelineEvent(String eventId, String journeyId, String userId,
                                TimelineMilestone milestone, TimeKind timeKind, Instant occurredAt,
                                String stationCode, String platform, String description,
                                String source, Instant sourceAsOf, long aggregateVersion) {
    }
}
