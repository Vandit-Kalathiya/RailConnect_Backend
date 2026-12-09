package com.railconnect.insight_service.journey.timeline;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the timeline projection's correctness under at-least-once, unordered delivery.
 * <p>
 * Two properties carry the weight: a duplicate event must not appear twice on a user's timeline, and
 * an out-of-order (older) event must not regress a milestone that has already advanced. Without
 * these, redelivery — which Kafka guarantees can happen — would corrupt the projection.
 */
@ExtendWith(MockitoExtension.class)
class TimelineProjectorTest {

    @Mock
    private TimelineItemRepository itemRepository;
    @Mock
    private TimelineCursorRepository cursorRepository;

    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");
    private static final String JOURNEY = "journey-1";
    private static final String USER = "user-1";

    private TimelineProjector projector;

    @BeforeEach
    void setUp() {
        projector = new TimelineProjector(itemRepository, cursorRepository,
                Clock.fixed(NOW, ZoneOffset.UTC));
        lenient().when(itemRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(cursorRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private TimelineProjector.TimelineEvent event(String eventId, TimelineMilestone milestone, long version) {
        return new TimelineProjector.TimelineEvent(eventId, JOURNEY, USER, milestone, TimeKind.ACTUAL,
                NOW, "NDLS", "3", "description", "simulation-service", NOW, version);
    }

    private void cursorAt(long version, String lastEventId) {
        TimelineCursorEntity cursor = new TimelineCursorEntity(JOURNEY, USER);
        cursor.setAggregateVersion(version);
        cursor.setLastEventId(lastEventId);
        when(cursorRepository.findById(JOURNEY)).thenReturn(Optional.of(cursor));
    }

    private void noExistingItem() {
        lenient().when(itemRepository.findByJourneyIdAndMilestone(anyString(), any())).thenReturn(Optional.empty());
    }

    // ------------------------------------------------------------ happy path

    @Test
    void aNewEventIsProjected() {
        cursorAt(0, null);
        noExistingItem();

        boolean applied = projector.apply(event("e-1", TimelineMilestone.BOOKING_CONFIRMED, 1));

        assertTrue(applied);
        verify(itemRepository).save(any(TimelineItemEntity.class));
        verify(cursorRepository).save(any(TimelineCursorEntity.class));
    }

    @Test
    void theProjectedItemCarriesItsProvenance() {
        cursorAt(0, null);
        noExistingItem();

        projector.apply(event("e-1", TimelineMilestone.DEPARTED, 1));

        var captor = org.mockito.ArgumentCaptor.forClass(TimelineItemEntity.class);
        verify(itemRepository).save(captor.capture());
        TimelineItemEntity saved = captor.getValue();

        assertEquals(TimelineMilestone.DEPARTED, saved.getMilestone());
        assertEquals(TimeKind.ACTUAL, saved.getTimeKind());
        assertEquals("simulation-service", saved.getSource());
        assertEquals("NDLS", saved.getStationCode());
        assertEquals(USER, saved.getUserId());
    }

    // ------------------------------------------------------------ duplicate delivery

    @Test
    void aRedeliveredEventIsIgnored() {
        // Kafka delivers at least once, so the same event arriving twice is normal, not exceptional.
        cursorAt(1, "e-1");
        noExistingItem();

        boolean applied = projector.apply(event("e-1", TimelineMilestone.BOOKING_CONFIRMED, 1));

        assertFalse(applied, "a duplicate must not be applied again");
        verify(itemRepository, never()).save(any());
    }

    @Test
    void aDuplicateDoesNotAppendASecondRow() {
        cursorAt(1, "e-1");
        noExistingItem();

        projector.apply(event("e-1", TimelineMilestone.DEPARTED, 1));

        // One row per (journey, milestone) is what stops a user seeing the same milestone twice.
        verify(itemRepository, never()).save(any());
    }

    // ------------------------------------------------------------ out-of-order delivery

    @Test
    void anOlderEventDoesNotRegressTheProjection() {
        cursorAt(5, "e-5");
        noExistingItem();

        boolean applied = projector.apply(event("e-2", TimelineMilestone.DEPARTED, 2));

        assertFalse(applied, "an event older than what was applied must be ignored");
        verify(itemRepository, never()).save(any());
    }

    @Test
    void aNewerEventAdvancesTheProjection() {
        cursorAt(2, "e-2");
        noExistingItem();

        boolean applied = projector.apply(event("e-5", TimelineMilestone.ARRIVED, 5));

        assertTrue(applied);
        var captor = org.mockito.ArgumentCaptor.forClass(TimelineCursorEntity.class);
        verify(cursorRepository).save(captor.capture());
        assertEquals(5, captor.getValue().getAggregateVersion());
        assertEquals("e-5", captor.getValue().getLastEventId());
    }

    @Test
    void anExistingMilestoneIsUpdatedRatherThanDuplicated() {
        cursorAt(1, "e-1");
        TimelineItemEntity existing = new TimelineItemEntity();
        existing.setJourneyId(JOURNEY);
        existing.setMilestone(TimelineMilestone.PLATFORM_CHANGED);
        existing.setAggregateVersion(1);
        when(itemRepository.findByJourneyIdAndMilestone(JOURNEY, TimelineMilestone.PLATFORM_CHANGED))
                .thenReturn(Optional.of(existing));

        // A platform change reported again with a newer version supersedes the earlier one.
        projector.apply(new TimelineProjector.TimelineEvent("e-2", JOURNEY, USER,
                TimelineMilestone.PLATFORM_CHANGED, TimeKind.ACTUAL, NOW, "NDLS", "7",
                "platform changed to 7", "simulation-service", NOW, 2));

        assertEquals(2, existing.getAggregateVersion());
        assertEquals("7", existing.getPlatform());
    }

    @Test
    void aStaleUpdateToAnExistingMilestoneIsRejected() {
        cursorAt(5, "e-5");
        TimelineItemEntity existing = new TimelineItemEntity();
        existing.setJourneyId(JOURNEY);
        existing.setMilestone(TimelineMilestone.DELAY_REPORTED);
        existing.setAggregateVersion(5);
        existing.setPlatform("3");
        // Lenient: the version guard rejects this event before the milestone lookup, so the stub is
        // intentionally unused — that early return is the behaviour under test.
        lenient().when(itemRepository.findByJourneyIdAndMilestone(JOURNEY, TimelineMilestone.DELAY_REPORTED))
                .thenReturn(Optional.of(existing));

        // A late-arriving older observation must not overwrite the newer one already projected.
        boolean applied = projector.apply(new TimelineProjector.TimelineEvent("e-2", JOURNEY, USER,
                TimelineMilestone.DELAY_REPORTED, TimeKind.ACTUAL, NOW, "NDLS", "1",
                "old report", "simulation-service", NOW, 2));

        assertFalse(applied);
        assertEquals("3", existing.getPlatform(), "the newer state must survive");
    }

    // ------------------------------------------------------------ malformed input

    @Test
    void aMalformedEventIsRejectedWithoutTouchingTheProjection() {
        assertFalse(projector.apply(null));
        assertFalse(projector.apply(new TimelineProjector.TimelineEvent("e", null, USER,
                TimelineMilestone.DEPARTED, TimeKind.ACTUAL, NOW, null, null, null, "s", NOW, 1)));
        assertFalse(projector.apply(new TimelineProjector.TimelineEvent("e", JOURNEY, USER,
                null, TimeKind.ACTUAL, NOW, null, null, null, "s", NOW, 1)));

        verify(itemRepository, never()).save(any());
    }

    // ------------------------------------------------------------ read and rebuild

    @Test
    void theTimelineIsReadInDisplayOrder() {
        when(itemRepository.findByJourneyIdOrderByOccurredAtAscMilestoneAsc(JOURNEY))
                .thenReturn(List.of());

        projector.getTimeline(JOURNEY);

        verify(itemRepository).findByJourneyIdOrderByOccurredAtAscMilestoneAsc(JOURNEY);
    }

    @Test
    void theCurrentVersionIsReportedForIncrementalFetches() {
        cursorAt(7, "e-7");

        assertEquals(7, projector.currentVersion(JOURNEY));
    }

    @Test
    void anUnknownJourneyReportsVersionZero() {
        when(cursorRepository.findById("unknown")).thenReturn(Optional.empty());

        assertEquals(0, projector.currentVersion("unknown"));
    }

    @Test
    void resetClearsBothItemsAndCursor() {
        projector.reset(JOURNEY);

        verify(itemRepository).deleteByJourneyId(JOURNEY);
        // Leaving the cursor behind would make every replayed event look stale, so the rebuild
        // would silently produce an empty timeline.
        verify(cursorRepository).deleteById(JOURNEY);
    }

    @Test
    void theOwnerIsReportedForOwnerScopedReads() {
        cursorAt(1, "e-1");

        assertEquals(Optional.of(USER), projector.ownerOf(JOURNEY));
    }

    @Test
    void anUnknownJourneyHasNoOwner() {
        when(cursorRepository.findById("unknown")).thenReturn(Optional.empty());

        assertEquals(Optional.empty(), projector.ownerOf("unknown"));
    }

    // ------------------------------------------------------------ entity guard

    @Test
    void applyIfNewerRejectsAnOlderVersionAtTheEntityLevel() {
        TimelineItemEntity item = new TimelineItemEntity();
        item.setAggregateVersion(5);

        boolean applied = item.applyIfNewer(3, TimeKind.ACTUAL, NOW, "NDLS", "1", "d", "s", NOW, NOW);

        assertFalse(applied);
        assertEquals(5, item.getAggregateVersion());
    }

    @Test
    void applyIfNewerAcceptsAnEqualVersionSoACorrectionCanLand() {
        // Equal is allowed: the cursor's event-id check already rejects a true duplicate, so an
        // equal version with a different event id is a correction rather than a redelivery.
        TimelineItemEntity item = new TimelineItemEntity();
        item.setAggregateVersion(5);

        boolean applied = item.applyIfNewer(5, TimeKind.ESTIMATED, NOW, "NDLS", "2", "revised", "s", NOW, NOW);

        assertTrue(applied);
        assertEquals(TimeKind.ESTIMATED, item.getTimeKind());
    }
}
