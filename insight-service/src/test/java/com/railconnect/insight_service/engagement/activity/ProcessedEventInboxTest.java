package com.railconnect.insight_service.engagement.activity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the two-layer inbox: Redis as a fast path, PostgreSQL as the authority.
 * <p>
 * The database is the authority because it can commit in the same transaction as the projection
 * writes. Redis cannot, so on its own it could never make "projection applied" and "event recorded"
 * atomic.
 */
@ExtendWith(MockitoExtension.class)
class ProcessedEventInboxTest {

    @Mock
    private ProcessedEventRepository repository;
    @Mock
    private IdempotencyGuard redisGuard;

    private ProcessedEventInbox inbox;

    @BeforeEach
    void setUp() {
        inbox = new ProcessedEventInbox(repository, redisGuard);
    }

    private static final String GROUP = "insight-service-group";

    // ------------------------------------------------------------ already-processed detection

    @Test
    void redisHitShortCircuitsWithoutQueryingTheDatabase() {
        when(redisGuard.isAlreadyProcessed("evt-1")).thenReturn(true);

        assertTrue(inbox.isAlreadyProcessed("evt-1", GROUP));
        verify(repository, never()).existsByEventIdAndConsumerGroup(anyString(), anyString());
    }

    @Test
    void redisMissFallsThroughToTheDatabase() {
        when(redisGuard.isAlreadyProcessed("evt-2")).thenReturn(false);
        when(repository.existsByEventIdAndConsumerGroup("evt-2", GROUP)).thenReturn(true);

        assertTrue(inbox.isAlreadyProcessed("evt-2", GROUP),
                "the database is the authority, so a Redis miss must not mean 'not processed'");
    }

    @Test
    void unknownEventIsNotAlreadyProcessed() {
        when(redisGuard.isAlreadyProcessed("evt-3")).thenReturn(false);
        when(repository.existsByEventIdAndConsumerGroup("evt-3", GROUP)).thenReturn(false);

        assertFalse(inbox.isAlreadyProcessed("evt-3", GROUP));
    }

    @Test
    void nullEventIdIsNeverConsideredProcessed() {
        assertFalse(inbox.isAlreadyProcessed(null, GROUP));
    }

    @Test
    void databaseFailureFailsOpenRatherThanDroppingEveryEvent() {
        when(redisGuard.isAlreadyProcessed("evt-4")).thenReturn(false);
        when(repository.existsByEventIdAndConsumerGroup("evt-4", GROUP))
                .thenThrow(new RuntimeException("database down"));

        // Degrading to at-least-once is the safe direction; treating everything as processed
        // would silently discard every event during an outage.
        assertFalse(inbox.isAlreadyProcessed("evt-4", GROUP));
    }

    // ------------------------------------------------------------ recording

    @Test
    void markProcessedPersistsTheEventAndUpdatesTheRedisCache() {
        when(repository.existsByEventIdAndConsumerGroup("evt-5", GROUP)).thenReturn(false);

        inbox.markProcessed("evt-5", "booking.events", "BookingConfirmed", GROUP, 2, 99L);

        verify(repository).save(any(ProcessedEventEntity.class));
        verify(redisGuard).markProcessed("evt-5");
    }

    @Test
    void markProcessedDoesNotInsertADuplicate() {
        when(repository.existsByEventIdAndConsumerGroup("evt-6", GROUP)).thenReturn(true);

        inbox.markProcessed("evt-6", "booking.events", "BookingConfirmed", GROUP, 0, 1L);

        verify(repository, never()).save(any(ProcessedEventEntity.class));
        // Redis is still refreshed so the fast path stays warm.
        verify(redisGuard).markProcessed("evt-6");
    }

    @Test
    void markProcessedWithNullIdIsANoOp() {
        inbox.markProcessed(null, "booking.events", "BookingConfirmed", GROUP, 0, 1L);

        verify(repository, never()).save(any(ProcessedEventEntity.class));
        verify(redisGuard, never()).markProcessed(anyString());
    }

    @Test
    void storedEntityCarriesTheKafkaCoordinates() {
        when(repository.existsByEventIdAndConsumerGroup("evt-7", GROUP)).thenReturn(false);

        inbox.markProcessed("evt-7", "feedback.events", "FeedbackSubmitted", GROUP, 3, 42L);

        var captor = org.mockito.ArgumentCaptor.forClass(ProcessedEventEntity.class);
        verify(repository).save(captor.capture());
        ProcessedEventEntity saved = captor.getValue();
        org.junit.jupiter.api.Assertions.assertEquals("evt-7", saved.getEventId());
        org.junit.jupiter.api.Assertions.assertEquals("feedback.events", saved.getTopic());
        org.junit.jupiter.api.Assertions.assertEquals("FeedbackSubmitted", saved.getEventType());
        org.junit.jupiter.api.Assertions.assertEquals(GROUP, saved.getConsumerGroup());
        org.junit.jupiter.api.Assertions.assertEquals(3, saved.getPartitionId());
        org.junit.jupiter.api.Assertions.assertEquals(42L, saved.getOffsetId());
    }

    // ------------------------------------------------------------ retention

    @Test
    void purgeDelegatesToTheRepository() {
        Instant cutoff = Instant.parse("2026-11-01T00:00:00Z");
        when(repository.deleteOlderThan(cutoff)).thenReturn(17);

        org.junit.jupiter.api.Assertions.assertEquals(17, inbox.purgeOlderThan(cutoff));
        verify(repository).deleteOlderThan(cutoff);
    }
}
