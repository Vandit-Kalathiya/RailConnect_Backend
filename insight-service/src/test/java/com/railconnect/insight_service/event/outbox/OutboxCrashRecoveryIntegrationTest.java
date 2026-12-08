package com.railconnect.insight_service.event.outbox;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies crash recovery: a row committed before a crash is still delivered afterwards.
 * <p>
 * This is the property the outbox exists for, and it cannot be shown with mocks — the whole point is
 * that the row survives in durable storage independently of the process that wrote it. The test
 * simulates a crash by committing a row and then never publishing it, which is exactly the state a
 * process leaves behind if it dies between the business commit and the Kafka send.
 * <p>
 * Runs against real PostgreSQL because the claim query uses {@code FOR UPDATE SKIP LOCKED} and
 * {@code jsonb}, neither of which H2 supports faithfully.
 */
@SpringBootTest
@ActiveProfiles("outboxit")
@EnabledIfSystemProperty(named = "outbox.schema.test", matches = "true")
class OutboxCrashRecoveryIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OutboxDeliveryTransactions transactions;

    private static final String TOPIC = "insight.events";

    private void insertPending(String id, Instant nextAttemptAt) {
        jdbcTemplate.update(
                "INSERT INTO outbox_event (id, aggregate_type, aggregate_id, event_type, topic, payload, "
                        + "status, next_attempt_at, attempts) "
                        + "VALUES (?, 'InsightEvent', 'agg-1', 'RECOMMENDATION_GENERATED', ?, "
                        + "'{\"eventType\":\"RECOMMENDATION_GENERATED\"}'::jsonb, 'PENDING', ?, 0)",
                id, TOPIC, java.sql.Timestamp.from(nextAttemptAt));
    }

    private void clearTable() {
        jdbcTemplate.update("DELETE FROM outbox_event");
    }

    // ------------------------------------------------------------ the core claim

    @Test
    void aRowCommittedBeforeACrashIsStillClaimableAfterwards() {
        clearTable();
        // The row was written and committed by a process that then died before publishing. From the
        // database's perspective this is indistinguishable from any other PENDING row.
        insertPending("crash-1", Instant.now().minusSeconds(1));

        // A brand-new poller instance (different owner) starts up and polls.
        int claimed = transactions.claimBatch("recovered-instance", Instant.now(),
                Instant.now().minus(Duration.ofMinutes(2)), 50);

        assertEquals(1, claimed, "a row left by a crashed process must be recoverable");

        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM outbox_event WHERE id = 'crash-1'", String.class);
        String owner = jdbcTemplate.queryForObject(
                "SELECT claimed_by FROM outbox_event WHERE id = 'crash-1'", String.class);
        assertEquals("IN_PROGRESS", status);
        assertEquals("recovered-instance", owner);
    }

    @Test
    void theCommittedRowSurvivesIndependentlyOfTheWritingProcess() {
        clearTable();
        insertPending("crash-2", Instant.now().minusSeconds(1));

        // Nothing in this test holds a reference to the row: it is read back purely from storage,
        // which is what makes the outbox crash-safe where an in-memory send was not.
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE id = 'crash-2' AND status = 'PENDING'",
                Integer.class);
        assertEquals(1, count);
    }

    // ------------------------------------------------------------ lease expiry (the crash case)

    @Test
    void aRowLeasedByACrashedPollerIsReclaimedAfterItsLeaseExpires() {
        clearTable();
        // A poller claimed this row and then died mid-publish: it is IN_PROGRESS with an old lease.
        jdbcTemplate.update(
                "INSERT INTO outbox_event (id, aggregate_type, aggregate_id, event_type, topic, payload, "
                        + "status, claimed_by, claimed_at, next_attempt_at, attempts) "
                        + "VALUES ('crash-3', 'InsightEvent', 'agg-1', 'RECOMMENDATION_GENERATED', ?, "
                        + "'{}'::jsonb, 'IN_PROGRESS', 'dead-instance', ?, ?, 1)",
                TOPIC,
                java.sql.Timestamp.from(Instant.now().minus(Duration.ofMinutes(10))),
                java.sql.Timestamp.from(Instant.now().minus(Duration.ofMinutes(10))));

        // A healthy poller with a 2-minute lease must treat the 10-minute-old claim as abandoned.
        int reclaimed = transactions.claimBatch("healthy-instance", Instant.now(),
                Instant.now().minus(Duration.ofMinutes(2)), 50);

        assertEquals(1, reclaimed, "an expired lease must be reclaimed rather than stranding the row");
        String owner = jdbcTemplate.queryForObject(
                "SELECT claimed_by FROM outbox_event WHERE id = 'crash-3'", String.class);
        assertEquals("healthy-instance", owner);
    }

    @Test
    void aLiveLeaseIsNotStolen() {
        clearTable();
        // A poller that is genuinely still working: its lease is fresh.
        jdbcTemplate.update(
                "INSERT INTO outbox_event (id, aggregate_type, aggregate_id, event_type, topic, payload, "
                        + "status, claimed_by, claimed_at, next_attempt_at, attempts) "
                        + "VALUES ('crash-4', 'InsightEvent', 'agg-1', 'RECOMMENDATION_GENERATED', ?, "
                        + "'{}'::jsonb, 'IN_PROGRESS', 'busy-instance', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                TOPIC);

        int claimed = transactions.claimBatch("other-instance", Instant.now(),
                Instant.now().minus(Duration.ofMinutes(2)), 50);

        assertEquals(0, claimed,
                "a live lease must not be stolen, or two pollers would publish the same event");
    }

    // ------------------------------------------------------------ state transitions

    @Test
    void aRecoveredRowCanBeMarkedPublished() {
        clearTable();
        insertPending("crash-5", Instant.now().minusSeconds(1));
        transactions.claimBatch("recovered-instance", Instant.now(),
                Instant.now().minus(Duration.ofMinutes(2)), 50);

        List<OutboxEventEntity> leased = transactions.leasedBy("recovered-instance");
        assertEquals(1, leased.size());
        OutboxEventEntity row = leased.get(0);

        transactions.markPublished(row);

        assertEquals(OutboxStatus.PUBLISHED, row.getStatus());
        assertNotNull(row.getPublishedAt());
        assertNull(row.getClaimedBy(), "the lease must be released so the row leaves the claim queue");

        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM outbox_event WHERE id = 'crash-5'", String.class);
        assertEquals("PUBLISHED", status, "the transition must be durable, not just in-memory");
    }

    @Test
    void aFailedPublishAfterRecoveryIsRetriedRatherThanLost() {
        clearTable();
        insertPending("crash-6", Instant.now().minusSeconds(1));
        transactions.claimBatch("recovered-instance", Instant.now(),
                Instant.now().minus(Duration.ofMinutes(2)), 50);

        OutboxEventEntity row = transactions.leasedBy("recovered-instance").get(0);
        transactions.recordFailure(row, "broker unavailable during recovery", 8,
                attempt -> Duration.ofSeconds(5));

        // Back to PENDING with a future retry, so the next poll picks it up.
        assertEquals(OutboxStatus.PENDING, row.getStatus());
        assertEquals(1, row.getAttempts());
        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM outbox_event WHERE id = 'crash-6'", String.class);
        assertEquals("PENDING", status);
        assertTrue(row.getNextAttemptAt().isAfter(Instant.now().minusSeconds(1)));

        clearTable();
    }

    @Test
    void anExhaustedRowStopsBeingClaimedButIsRetainedForReplay() {
        clearTable();
        // A row that has exhausted every attempt: FAILED rows must not be re-claimed by the poller,
        // otherwise it would retry forever, but they must remain for an operator to replay.
        jdbcTemplate.update(
                "INSERT INTO outbox_event (id, aggregate_type, aggregate_id, event_type, topic, payload, "
                        + "status, attempts, last_error, next_attempt_at) "
                        + "VALUES ('crash-7', 'InsightEvent', 'agg-1', 'RECOMMENDATION_GENERATED', ?, "
                        + "'{}'::jsonb, 'FAILED', 8, 'permanent', CURRENT_TIMESTAMP)",
                TOPIC);

        int claimed = transactions.claimBatch("poller", Instant.now(),
                Instant.now().minus(Duration.ofMinutes(2)), 50);
        assertEquals(0, claimed, "a terminally failed row must not be retried by the poller");

        Integer retained = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE id = 'crash-7'", Integer.class);
        assertEquals(1, retained, "it must be retained so an operator can inspect and replay it");

        clearTable();
    }

    @Test
    void aRowScheduledForTheFutureIsNotClaimedYet() {
        clearTable();
        insertPending("crash-8", Instant.now().plus(Duration.ofMinutes(10)));

        int claimed = transactions.claimBatch("poller", Instant.now(),
                Instant.now().minus(Duration.ofMinutes(2)), 50);

        assertEquals(0, claimed, "backoff must be respected; the row is not due yet");
        clearTable();
    }

    @Test
    void multiplePendingRowsAreClaimedInOneBatch() {
        clearTable();
        insertPending("batch-1", Instant.now().minusSeconds(3));
        insertPending("batch-2", Instant.now().minusSeconds(2));
        insertPending("batch-3", Instant.now().minusSeconds(1));

        int claimed = transactions.claimBatch("poller", Instant.now(),
                Instant.now().minus(Duration.ofMinutes(2)), 50);

        assertEquals(3, claimed);
        assertEquals(3, transactions.leasedBy("poller").size());
        clearTable();
    }
}
