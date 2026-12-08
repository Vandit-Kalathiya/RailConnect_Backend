package com.railconnect.insight_service.event.outbox;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;

/**
 * Verifies the outbox row state transitions and their persistence.
 * <p>
 * These live here rather than in the scheduler test because they are the actual correctness
 * properties: a delivered row is marked published, a failed one backs off, and an exhausted one is
 * retained as FAILED for replay rather than discarded. The scheduler test covers orchestration only.
 */
@ExtendWith(MockitoExtension.class)
class OutboxDeliveryTransactionsTest {

    @Mock
    private OutboxEventRepository outboxRepository;
    @Mock
    private jakarta.persistence.EntityManager entityManager;

    private OutboxDeliveryTransactions transactions;

    @BeforeEach
    void setUp() {
        transactions = new OutboxDeliveryTransactions(outboxRepository, entityManager);
    }

    private OutboxEventEntity row(int attempts) {
        OutboxEventEntity row = new OutboxEventEntity();
        row.setAggregateId("agg-1");
        row.setEventType("RECOMMENDATION_GENERATED");
        row.setTopic("insight.events");
        row.setPayload("{}");
        row.setAttempts(attempts);
        row.claim("owner-1", Instant.now());
        return row;
    }

    private static final java.util.function.IntFunction<Duration> BACKOFF =
            attempt -> Duration.ofSeconds(5L * attempt);

    // ------------------------------------------------------------ success

    @Test
    void markPublishedSetsPublishedStateAndReleasesTheLease() {
        OutboxEventEntity row = row(0);

        transactions.markPublished(row);

        assertEquals(OutboxStatus.PUBLISHED, row.getStatus());
        assertNotNull(row.getPublishedAt());
        assertNull(row.getClaimedBy(), "the lease must be released so the row leaves the claim queue");
        assertNull(row.getClaimedAt());
        verify(outboxRepository).save(row);
    }

    // ------------------------------------------------------------ retryable failure

    @Test
    void recordFailureReturnsTheRowToPendingWithABackoff() {
        OutboxEventEntity row = row(0);

        transactions.recordFailure(row, "broker unavailable", 8, BACKOFF);

        assertEquals(OutboxStatus.PENDING, row.getStatus(), "a retryable failure must be retried");
        assertEquals(1, row.getAttempts());
        assertEquals("broker unavailable", row.getLastError());
        assertNull(row.getClaimedBy(), "the lease must be released so the row can be reclaimed");
        assertTrue(row.getNextAttemptAt().isAfter(Instant.now().minusSeconds(1)),
                "the next attempt must be scheduled in the future");
    }

    @Test
    void recordFailureUsesTheSuppliedBackoffFunction() {
        OutboxEventEntity row = row(2);

        Instant before = Instant.now();
        transactions.recordFailure(row, "err", 8, attempt -> Duration.ofSeconds(60));

        // attempt 3 -> 60s per the function above.
        assertTrue(row.getNextAttemptAt().isAfter(before.plusSeconds(50)),
                "the backoff function must determine the next attempt time");
    }

    // ------------------------------------------------------------ terminal failure

    @Test
    void recordFailureMarksTheRowFailedOnceAttemptsAreExhausted() {
        OutboxEventEntity row = row(2); // maxAttempts = 3, so this attempt exhausts it

        transactions.recordFailure(row, "permanent", 3, BACKOFF);

        assertEquals(OutboxStatus.FAILED, row.getStatus());
        assertEquals("permanent", row.getLastError());
        assertNull(row.getClaimedBy());
        verify(outboxRepository).save(row);
    }

    @Test
    void exhaustedRowIsRetainedNotDeleted() {
        OutboxEventEntity row = row(7);

        transactions.recordFailure(row, "still failing", 8, BACKOFF);

        assertEquals(OutboxStatus.FAILED, row.getStatus());
        // Retained so an operator can inspect and replay it; deleting would recreate silent loss.
        verify(outboxRepository, org.mockito.Mockito.never()).delete(org.mockito.ArgumentMatchers.any());
        verify(outboxRepository).save(row);
    }

    // ------------------------------------------------------------ error text handling

    @Test
    void longErrorMessagesAreTruncatedToFitTheColumn() {
        OutboxEventEntity row = row(0);
        String huge = "x".repeat(5000);

        transactions.recordFailure(row, huge, 8, BACKOFF);

        assertNotNull(row.getLastError());
        assertTrue(row.getLastError().length() <= 1000,
                "the message must fit the column, but was " + row.getLastError().length());
    }

    // ------------------------------------------------------------ claiming

    @Test
    void claimBatchExecutesTheNativeClaimQuery() {
        jakarta.persistence.Query query = org.mockito.Mockito.mock(jakarta.persistence.Query.class);
        org.mockito.Mockito.when(entityManager.createNativeQuery(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(query);
        org.mockito.Mockito.when(query.setParameter(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any())).thenReturn(query);
        org.mockito.Mockito.when(query.executeUpdate()).thenReturn(3);

        int claimed = transactions.claimBatch("owner-9", Instant.parse("2026-12-07T10:00:00Z"),
                Instant.parse("2026-12-07T09:58:00Z"), 25);

        assertEquals(3, claimed);
        // Every placeholder in the SQL must be bound, or the statement fails at execution.
        verify(query).setParameter("owner", "owner-9");
        verify(query).setParameter("now", java.sql.Timestamp.from(Instant.parse("2026-12-07T10:00:00Z")));
        verify(query).setParameter("leaseCutoff", java.sql.Timestamp.from(Instant.parse("2026-12-07T09:58:00Z")));
        verify(query).setParameter("batchSize", 25);
        verify(query).executeUpdate();
    }

    @Test
    void claimBatchFailureReturnsZeroRatherThanPropagating() {
        org.mockito.Mockito.when(entityManager.createNativeQuery(org.mockito.ArgumentMatchers.anyString()))
                .thenThrow(new RuntimeException("database down"));

        // A failed claim must not crash the scheduled poll; the next tick retries.
        assertEquals(0, transactions.claimBatch("owner-1", Instant.now(), Instant.now(), 10));
    }

    // ------------------------------------------------------------ health counts

    @Test
    void countsAreReportedFromTheRepository() {
        org.mockito.Mockito.when(outboxRepository.countByStatus(OutboxStatus.PENDING)).thenReturn(4L);
        org.mockito.Mockito.when(outboxRepository.countByStatus(OutboxStatus.FAILED)).thenReturn(1L);

        assertEquals(4L, transactions.pendingCount());
        assertEquals(1L, transactions.failedCount());
    }
}
