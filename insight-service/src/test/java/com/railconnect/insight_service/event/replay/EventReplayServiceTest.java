package com.railconnect.insight_service.event.replay;

import com.railconnect.insight_service.event.outbox.OutboxEventEntity;
import com.railconnect.insight_service.event.outbox.OutboxEventRepository;
import com.railconnect.insight_service.event.outbox.OutboxMessagePublisher;
import com.railconnect.insight_service.event.outbox.OutboxStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies operator-initiated replay.
 * <p>
 * Replay republishes historical production events, so the properties that matter are: only
 * terminally-failed rows are eligible, every request is recorded with its requester for audit, and
 * the batch is bounded so one call cannot flood the topic.
 */
@ExtendWith(MockitoExtension.class)
class EventReplayServiceTest {

    @Mock
    private OutboxEventRepository outboxRepository;
    @Mock
    private ReplayJobRepository replayJobRepository;

    private OutboxMessagePublisher publisher;
    private EventReplayService service;

    @BeforeEach
    void setUp() {
        publisher = org.mockito.Mockito.mock(OutboxMessagePublisher.class);
        service = new EventReplayService(outboxRepository, replayJobRepository, publisher);
        lenient().when(replayJobRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private OutboxEventEntity failedRow(String id) {
        OutboxEventEntity row = new OutboxEventEntity();
        row.setId(id);
        row.setAggregateId("agg-1");
        row.setEventType("RECOMMENDATION_GENERATED");
        row.setTopic("insight.events");
        row.setPayload("{}");
        row.setStatus(OutboxStatus.FAILED);
        row.setAttempts(8);
        return row;
    }

    // ------------------------------------------------------------ happy path

    @Test
    void replaysASingleFailedEventAndRecordsTheJob() throws Exception {
        OutboxEventEntity row = failedRow("evt-1");
        when(outboxRepository.findById("evt-1")).thenReturn(Optional.of(row));

        EventReplayService.ReplayResult result = service.replay("operator-1",
                EventReplayService.ReplayScope.FAILURE, "evt-1", null, null, null);

        verify(publisher).publish(row);
        assertEquals(1, result.eventsMatched());
        assertEquals(1, result.eventsReplayed());
        assertTrue(result.failures().isEmpty());
        assertEquals(ReplayStatus.COMPLETED, result.status());
        assertNotNull(result.jobId());
        verify(replayJobRepository, org.mockito.Mockito.atLeastOnce()).save(any(ReplayJobEntity.class));
    }

    @Test
    void aSuccessfullyReplayedRowIsMarkedPublished() throws Exception {
        OutboxEventEntity row = failedRow("evt-2");
        when(outboxRepository.findById("evt-2")).thenReturn(Optional.of(row));

        service.replay("operator-1", EventReplayService.ReplayScope.FAILURE, "evt-2", null, null, null);

        assertEquals(OutboxStatus.PUBLISHED, row.getStatus(),
                "a replayed row must leave the failed set so it is not replayed again");
        verify(outboxRepository).save(row);
    }

    @Test
    void replaysEveryFailedEventForATopic() throws Exception {
        when(outboxRepository.findByStatusAndTopicOrderByCreatedAtAsc(eq(OutboxStatus.FAILED), eq("insight.events"), any()))
                .thenReturn(List.of(failedRow("a"), failedRow("b"), failedRow("c")));

        EventReplayService.ReplayResult result = service.replay("operator-1",
                EventReplayService.ReplayScope.TOPIC, "insight.events", null, null, 10);

        assertEquals(3, result.eventsMatched());
        assertEquals(3, result.eventsReplayed());
        verify(publisher, org.mockito.Mockito.times(3)).publish(any());
    }

    // ------------------------------------------------------------ eligibility

    @Test
    void aNonFailedEventIsNotReplayable() {
        OutboxEventEntity published = failedRow("evt-3");
        published.setStatus(OutboxStatus.PUBLISHED);
        when(outboxRepository.findById("evt-3")).thenReturn(Optional.of(published));

        EventReplayService.ReplayResult result = service.replay("operator-1",
                EventReplayService.ReplayScope.FAILURE, "evt-3", null, null, null);

        assertEquals(0, result.eventsMatched(),
                "only terminally-failed events may be replayed; a published one would duplicate");
    }

    @Test
    void anUnknownEventIdMatchesNothing() {
        when(outboxRepository.findById("missing")).thenReturn(Optional.empty());

        EventReplayService.ReplayResult result = service.replay("operator-1",
                EventReplayService.ReplayScope.FAILURE, "missing", null, null, null);

        assertEquals(0, result.eventsMatched());
        assertEquals(0, result.eventsReplayed());
    }

    // ------------------------------------------------------------ audit

    @Test
    void theRequestingOperatorIsRecorded() {
        when(outboxRepository.findById("evt-4")).thenReturn(Optional.of(failedRow("evt-4")));

        service.replay("operator-42", EventReplayService.ReplayScope.FAILURE, "evt-4", null, null, null);

        var captor = org.mockito.ArgumentCaptor.forClass(ReplayJobEntity.class);
        verify(replayJobRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        ReplayJobEntity job = captor.getAllValues().get(captor.getAllValues().size() - 1);
        assertEquals("operator-42", job.getRequestedBy(),
                "who replayed production events must be recorded for audit");
        assertNotNull(job.getCompletedAt());
    }

    @Test
    void theJobRecordsTheScopeAndWindow() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-07T00:00:00Z");
        when(outboxRepository.findFailedBetween(eq(from), eq(to), any())).thenReturn(List.of());

        service.replay("operator-1", EventReplayService.ReplayScope.WINDOW, null, from, to, 5);

        var captor = org.mockito.ArgumentCaptor.forClass(ReplayJobEntity.class);
        verify(replayJobRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        ReplayJobEntity job = captor.getAllValues().get(0);
        assertEquals(EventReplayService.ReplayScope.WINDOW, job.getScope());
        assertEquals(from, job.getFromTime());
        assertEquals(to, job.getToTime());
    }

    // ------------------------------------------------------------ bounds and failure

    @Test
    void theBatchIsBoundedRegardlessOfTheRequestedLimit() {
        when(outboxRepository.findByStatusAndTopicOrderByCreatedAtAsc(any(), anyString(), any()))
                .thenReturn(List.of());

        service.replay("operator-1", EventReplayService.ReplayScope.TOPIC, "insight.events",
                null, null, 1_000_000);

        var captor = org.mockito.ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
        verify(outboxRepository).findByStatusAndTopicOrderByCreatedAtAsc(any(), anyString(), captor.capture());
        assertEquals(EventReplayService.MAX_REPLAY_BATCH, captor.getValue().getPageSize(),
                "one call must not be able to flood the topic");
    }

    @Test
    void aNonPositiveLimitIsRaisedToAtLeastOne() {
        when(outboxRepository.findByStatusAndTopicOrderByCreatedAtAsc(any(), anyString(), any()))
                .thenReturn(List.of());

        service.replay("operator-1", EventReplayService.ReplayScope.TOPIC, "insight.events", null, null, 0);

        var captor = org.mockito.ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
        verify(outboxRepository).findByStatusAndTopicOrderByCreatedAtAsc(any(), anyString(), captor.capture());
        assertEquals(1, captor.getValue().getPageSize());
    }

    @Test
    void oneFailingEventDoesNotAbortTheRestOfTheBatch() throws Exception {
        OutboxEventEntity bad = failedRow("bad");
        OutboxEventEntity good = failedRow("good");
        when(outboxRepository.findByStatusAndTopicOrderByCreatedAtAsc(any(), anyString(), any()))
                .thenReturn(List.of(bad, good));
        doThrow(new RuntimeException("broker rejected")).when(publisher).publish(bad);

        EventReplayService.ReplayResult result = service.replay("operator-1",
                EventReplayService.ReplayScope.TOPIC, "insight.events", null, null, 10);

        assertEquals(2, result.eventsMatched());
        assertEquals(1, result.eventsReplayed(), "the good event must still be replayed");
        assertFalse(result.failures().isEmpty());
        assertEquals(ReplayStatus.FAILED, result.status(), "a partial failure must be visible in the audit");
        assertEquals(OutboxStatus.FAILED, bad.getStatus(), "a row that failed again stays failed");
    }

    @Test
    void aCatastrophicFailureIsRecordedAndRethrown() {
        when(outboxRepository.findById("evt-9")).thenThrow(new RuntimeException("database down"));

        assertThrows(RuntimeException.class, () -> service.replay("operator-1",
                EventReplayService.ReplayScope.FAILURE, "evt-9", null, null, null));

        var captor = org.mockito.ArgumentCaptor.forClass(ReplayJobEntity.class);
        verify(replayJobRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        ReplayJobEntity job = captor.getAllValues().get(captor.getAllValues().size() - 1);
        assertEquals(ReplayStatus.FAILED, job.getStatus());
        assertNotNull(job.getErrorMessage());
    }

    @Test
    void historyIsReturnedFromTheRepository() {
        when(replayJobRepository.findAllByOrderByStartedAtDesc(any())).thenReturn(List.of());
        assertTrue(service.history(org.springframework.data.domain.PageRequest.of(0, 10)).isEmpty());
        verify(replayJobRepository).findAllByOrderByStartedAtDesc(any());
    }
}
