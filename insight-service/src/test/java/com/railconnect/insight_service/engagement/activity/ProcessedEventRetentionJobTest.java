package com.railconnect.insight_service.engagement.activity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies inbox retention.
 * <p>
 * The table grows one row per consumed event, so without pruning it would eventually dominate the
 * database. The cutoff must also be computed from the configured window rather than a hardcoded
 * value, because deleting rows too early would let an old event be reprocessed.
 */
@ExtendWith(MockitoExtension.class)
class ProcessedEventRetentionJobTest {

    @Mock
    private ProcessedEventInbox inbox;

    private ProcessedEventRetentionJob job;

    @BeforeEach
    void setUp() {
        job = new ProcessedEventRetentionJob(inbox, Duration.ofDays(30));
    }

    @Test
    void purgeUsesTheConfiguredRetentionWindow() {
        when(inbox.purgeOlderThan(any())).thenReturn(5);

        Instant before = Instant.now().minus(Duration.ofDays(30));
        job.purgeExpiredEntries();
        Instant after = Instant.now().minus(Duration.ofDays(30));

        var captor = org.mockito.ArgumentCaptor.forClass(Instant.class);
        verify(inbox).purgeOlderThan(captor.capture());
        Instant cutoff = captor.getValue();

        // The cutoff must be ~30 days ago, not "now" or some other value.
        org.junit.jupiter.api.Assertions.assertFalse(cutoff.isBefore(before.minusSeconds(5)),
                "cutoff should be about 30 days ago, was " + cutoff);
        org.junit.jupiter.api.Assertions.assertFalse(cutoff.isAfter(after.plusSeconds(5)),
                "cutoff should be about 30 days ago, was " + cutoff);
    }

    @Test
    void purgeDeletesNothingWhenTheWindowIsEmpty() {
        when(inbox.purgeOlderThan(any())).thenReturn(0);

        job.purgeExpiredEntries();

        verify(inbox).purgeOlderThan(any());
    }

    @Test
    void aPurgeFailureIsContained() {
        doThrow(new RuntimeException("database unavailable")).when(inbox).purgeOlderThan(any());

        // Retention is housekeeping: a blip must not surface as an application error or kill the
        // scheduler thread. The next run retries.
        job.purgeExpiredEntries();

        verify(inbox).purgeOlderThan(any());
    }

    @Test
    void theRetentionWindowIsReported() {
        assertEquals(Duration.ofDays(30), job.retention());
    }
}
