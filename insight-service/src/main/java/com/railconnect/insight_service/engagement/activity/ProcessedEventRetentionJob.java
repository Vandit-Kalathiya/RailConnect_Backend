package com.railconnect.insight_service.engagement.activity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Periodically prunes the durable inbox.
 * <p>
 * {@code processed_event} grows by one row per consumed event forever, so without this it would
 * eventually dominate the database. The retention window must comfortably exceed the longest
 * realistic redelivery or consumer-lag window: a row deleted too early would let an old event be
 * reprocessed, so the default is deliberately generous rather than aggressive.
 */
@Component
@ConditionalOnProperty(name = "railconnect.inbox.retention.enabled", havingValue = "true", matchIfMissing = true)
public class ProcessedEventRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(ProcessedEventRetentionJob.class);

    private final ProcessedEventInbox inbox;
    private final Duration retention;

    public ProcessedEventRetentionJob(
            ProcessedEventInbox inbox,
            @Value("${railconnect.inbox.retention.period:P30D}") Duration retention) {
        this.inbox = inbox;
        this.retention = retention;
    }

    /**
     * Deletes inbox rows older than the retention window.
     * <p>
     * Runs daily by default (cron is configurable). A failure is logged and swallowed: retention is
     * housekeeping, and a database blip must not take down the scheduler thread or surface as an
     * application error.
     */
    @Scheduled(cron = "${railconnect.inbox.retention.cron:0 30 3 * * *}")
    public void purgeExpiredEntries() {
        Instant cutoff = Instant.now().minus(retention);
        try {
            int deleted = inbox.purgeOlderThan(cutoff);
            if (deleted > 0) {
                log.info("Inbox retention: purged {} processed-event rows older than {} (cutoff {})",
                        deleted, retention, cutoff);
            } else {
                log.debug("Inbox retention: nothing to purge before {}", cutoff);
            }
        } catch (Exception ex) {
            log.warn("Inbox retention purge failed (will retry on the next run): {}", ex.getMessage(), ex);
        }
    }

    /** Exposed for tests and health reporting. */
    Duration retention() {
        return retention;
    }
}
