package com.railconnect.insight_service.event.outbox;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the outbox poller's orchestration: it claims a leased batch, publishes each row, and
 * applies backoff or terminal failure through the real {@link OutboxDeliveryTransactions}.
 * <p>
 * The real transaction bean is used (backed by a mocked repository) rather than a mocked one, so the
 * state assertions below exercise the actual transition logic instead of a stub that could drift
 * from it.
 */
@ExtendWith(MockitoExtension.class)
class OutboxPublisherSchedulerTest {

    @Mock
    private OutboxEventRepository outboxRepository;
    @Mock
    private jakarta.persistence.EntityManager entityManager;

    private OutboxMessagePublisher publisher;
    private OutboxPublisherScheduler scheduler;

    @BeforeEach
    void setUp() {
        publisher = org.mockito.Mockito.mock(OutboxMessagePublisher.class);
        OutboxDeliveryTransactions transactions = new OutboxDeliveryTransactions(outboxRepository, entityManager);
        scheduler = new OutboxPublisherScheduler(
                transactions, publisher,
                50, Duration.ofMinutes(2), 3,
                Duration.ofSeconds(5), Duration.ofMinutes(10));
    }

    private OutboxEventEntity row(int attempts) {
        OutboxEventEntity row = new OutboxEventEntity();
        row.setAggregateId("agg-1");
        row.setEventType("RECOMMENDATION_GENERATED");
        row.setTopic("insight.events");
        row.setPayload("{}");
        row.setAttempts(attempts);
        row.claim("insight-owner", Instant.now());
        return row;
    }

    private void claimReturns(OutboxEventEntity... rows) {
        jakarta.persistence.Query claimQuery = claimQueryFor(rows.length);
        lenient().when(entityManager.createNativeQuery(anyString())).thenReturn(claimQuery);
        lenient().when(outboxRepository.findByStatusAndClaimedByOrderByCreatedAtAsc(any(), anyString()))
                .thenReturn(List.of(rows));
    }

    /**
     * A native query stub reporting {@code updated} rows claimed.
     * <p>
     * Built with plain Mockito calls rather than a nested {@code when(...)} so it can be used as an
     * argument to another stubbing without tripping Mockito's unfinished-stubbing detection.
     */
    private jakarta.persistence.Query claimQueryFor(int updated) {
        jakarta.persistence.Query query = org.mockito.Mockito.mock(jakarta.persistence.Query.class);
        org.mockito.Mockito.lenient().when(query.setParameter(anyString(), any())).thenReturn(query);
        org.mockito.Mockito.lenient().when(query.executeUpdate()).thenReturn(updated);
        return query;
    }

    // ------------------------------------------------------------ happy path

    @Test
    void successfulPublishMarksTheRowPublished() throws Exception {
        OutboxEventEntity row = row(0);
        claimReturns(row);

        scheduler.publishPendingEvents();

        verify(publisher).publish(row);
        verify(outboxRepository).save(row);
        assertEquals(OutboxStatus.PUBLISHED, row.getStatus());
    }

    @Test
    void noClaimedRowsMeansNoPublishingWork() throws Exception {
        jakarta.persistence.Query claimQuery = claimQueryFor(0);
        when(entityManager.createNativeQuery(anyString())).thenReturn(claimQuery);

        scheduler.publishPendingEvents();

        verify(publisher, never()).publish(any());
        verify(outboxRepository, never()).save(any());
    }

    // ------------------------------------------------------------ retry and failure

    @Test
    void failedPublishSchedulesARetryRatherThanDroppingTheEvent() throws Exception {
        OutboxEventEntity row = row(0);
        claimReturns(row);
        doThrow(new RuntimeException("broker unavailable")).when(publisher).publish(any());

        scheduler.publishPendingEvents();

        // The row must survive for another attempt, not vanish.
        verify(outboxRepository).save(row);
        assertEquals(OutboxStatus.PENDING, row.getStatus(), "a retryable failure returns to PENDING");
        assertEquals(1, row.getAttempts());
        assertTrue(row.getLastError().contains("broker unavailable"));
    }

    @Test
    void exhaustedAttemptsMarkTheRowFailedAndRetainIt() throws Exception {
        OutboxEventEntity row = row(2); // maxAttempts is 3, so this attempt exhausts it
        claimReturns(row);
        doThrow(new RuntimeException("permanent failure")).when(publisher).publish(any());

        scheduler.publishPendingEvents();

        assertEquals(OutboxStatus.FAILED, row.getStatus());
        verify(outboxRepository).save(row);
        // FAILED rows are retained (not deleted) so an operator can inspect and replay them.
        verify(outboxRepository, never()).delete(any());
    }

    @Test
    void oneFailingRowDoesNotPreventOthersInTheSameBatch() throws Exception {
        OutboxEventEntity bad = row(2);
        OutboxEventEntity good = row(0);
        claimReturns(bad, good);
        doThrow(new RuntimeException("boom")).when(publisher).publish(bad);

        scheduler.publishPendingEvents();

        assertEquals(OutboxStatus.FAILED, bad.getStatus());
        assertEquals(OutboxStatus.PUBLISHED, good.getStatus(), "a later row must still be delivered");
    }

    // ------------------------------------------------------------ backoff

    @Test
    void backoffGrowsExponentiallyAndIsCapped() {
        // initial 5s, doubling, capped at 10m
        assertEquals(Duration.ofSeconds(5), scheduler.backoffFor(1));
        assertEquals(Duration.ofSeconds(10), scheduler.backoffFor(2));
        assertEquals(Duration.ofSeconds(20), scheduler.backoffFor(3));
        assertEquals(Duration.ofSeconds(40), scheduler.backoffFor(4));
        assertEquals(Duration.ofMinutes(10), scheduler.backoffFor(20));
        assertEquals(Duration.ofMinutes(10), scheduler.backoffFor(50));
    }

    @Test
    void backoffNeverOverflowsForALargeAttemptCount() {
        // A naive 1L << attempt wraps negative and would schedule a retry in the past.
        Duration backoff = scheduler.backoffFor(1000);
        assertEquals(Duration.ofMinutes(10), backoff);
        assertTrue(backoff.isPositive());
    }

    // ------------------------------------------------------------ lease

    @Test
    void claimUsesALeaseCutoffSoCrashedPollersAreRecovered() {
        jakarta.persistence.Query query = claimQueryFor(0);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);

        Instant before = Instant.now();
        scheduler.publishPendingEvents();

        ArgumentCaptor<Object> nowCaptor = ArgumentCaptor.forClass(Object.class);
        ArgumentCaptor<Object> cutoffCaptor = ArgumentCaptor.forClass(Object.class);
        verify(query).setParameter(org.mockito.ArgumentMatchers.eq("now"), nowCaptor.capture());
        verify(query).setParameter(org.mockito.ArgumentMatchers.eq("leaseCutoff"), cutoffCaptor.capture());

        Instant now = ((java.sql.Timestamp) nowCaptor.getValue()).toInstant();
        Instant leaseCutoff = ((java.sql.Timestamp) cutoffCaptor.getValue()).toInstant();

        assertTrue(now.isAfter(before.minusSeconds(1)));
        assertTrue(leaseCutoff.isBefore(now), "the lease cutoff must be in the past");
        assertEquals(Duration.ofMinutes(2), Duration.between(leaseCutoff, now),
                "the cutoff must be exactly one lease duration behind now");
    }

    @Test
    void claimFailureIsContainedRatherThanCrashingTheScheduler() throws Exception {
        when(entityManager.createNativeQuery(anyString()))
                .thenThrow(new RuntimeException("database down"));

        // Must not propagate: the next scheduled poll should still run.
        scheduler.publishPendingEvents();

        verify(publisher, never()).publish(any());
    }

    // ------------------------------------------------------------ health surface

    @Test
    void pendingAndFailedCountsAreReported() {
        when(outboxRepository.countByStatus(OutboxStatus.PENDING)).thenReturn(7L);
        when(outboxRepository.countByStatus(OutboxStatus.FAILED)).thenReturn(2L);

        assertEquals(7L, scheduler.pendingCount());
        assertEquals(2L, scheduler.failedCount());
    }
}
