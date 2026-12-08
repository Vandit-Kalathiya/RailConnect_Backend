package com.railconnect.insight_service.event.outbox;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the V5 outbox migration against a real PostgreSQL instance.
 * <p>
 * Unit tests mock the repository, so they cannot prove the schema is valid, that the partial indexes
 * exist, or that the native claim query — which uses {@code FOR UPDATE SKIP LOCKED} — is accepted by
 * the database. Those are exactly the parts most likely to break, so they are checked here.
 * <p>
 * Opt-in via {@code -Doutbox.schema.test=true} because it needs a live database; it is skipped by
 * default so the suite still runs without infrastructure.
 */
@SpringBootTest
@ActiveProfiles("outboxit")
@EnabledIfSystemProperty(named = "outbox.schema.test", matches = "true")
class OutboxSchemaIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OutboxDeliveryTransactions transactions;

    /**
     * Starts every test from an empty outbox table.
     * <p>
     * The claim query takes a bounded, ordered batch, so rows left by an earlier test would be
     * claimed ahead of this test's own row and the assertions would depend on execution order.
     * Clearing here makes each test independent of the others.
     */
    @org.junit.jupiter.api.BeforeEach
    void clearOutbox() {
        jdbcTemplate.update("DELETE FROM outbox_event");
    }

    @Test
    void migrationCreatesTheOutboxTables() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema = 'public' AND table_name IN "
                        + "('outbox_event','event_failure','replay_job','processed_event','consumed_event_failure')",
                String.class);

        assertTrue(tables.contains("outbox_event"), "outbox_event must exist");
        assertTrue(tables.contains("event_failure"), "event_failure must exist");
        assertTrue(tables.contains("replay_job"), "replay_job must exist");
        assertTrue(tables.contains("processed_event"), "processed_event must exist (V6)");
        assertTrue(tables.contains("consumed_event_failure"), "consumed_event_failure must exist (V6)");
    }

    @Test
    void processedEventHasTheExpectedColumns() {
        List<Map<String, Object>> columns = jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_name = 'processed_event'");
        List<String> names = columns.stream().map(c -> String.valueOf(c.get("column_name"))).toList();

        for (String expected : List.of("event_id", "topic", "event_type", "consumer_group",
                "partition_id", "offset_id", "processed_at")) {
            assertTrue(names.contains(expected), "processed_event is missing column: " + expected);
        }
    }

    @Test
    void replayJobHasTheExpectedColumns() {
        List<Map<String, Object>> columns = jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_name = 'replay_job'");
        List<String> names = columns.stream().map(c -> String.valueOf(c.get("column_name"))).toList();

        for (String expected : List.of("id", "requested_by", "scope", "scope_value", "from_time",
                "to_time", "status", "events_matched", "events_replayed", "error_message",
                "started_at", "completed_at")) {
            assertTrue(names.contains(expected), "replay_job is missing column: " + expected);
        }
    }

    @Test
    void outboxEventHasTheExpectedColumns() {
        List<Map<String, Object>> columns = jdbcTemplate.queryForList(
                "SELECT column_name, data_type FROM information_schema.columns "
                        + "WHERE table_name = 'outbox_event'");

        List<String> names = columns.stream().map(c -> String.valueOf(c.get("column_name"))).toList();
        for (String expected : List.of("id", "aggregate_type", "aggregate_id", "event_type", "topic",
                "payload", "correlation_id", "status", "attempts", "claimed_by", "claimed_at",
                "next_attempt_at", "last_error", "published_at", "created_at")) {
            assertTrue(names.contains(expected), "outbox_event is missing column: " + expected);
        }

        // payload must be JSONB, not text: the entity stores JSON and Postgres validates it.
        Object payloadType = columns.stream()
                .filter(c -> "payload".equals(c.get("column_name")))
                .map(c -> c.get("data_type"))
                .findFirst()
                .orElse(null);
        assertEquals("jsonb", String.valueOf(payloadType));
    }

    @Test
    void statusCheckConstraintRejectsAnUnknownValue() {
        // The CHECK constraint is what keeps a typo from silently creating an unreachable row.
        assertThrowsForBadStatus("BOGUS_STATUS");
    }

    private void assertThrowsForBadStatus(String status) {
        try {
            jdbcTemplate.update(
                    "INSERT INTO outbox_event (id, aggregate_type, aggregate_id, event_type, topic, payload, status) "
                            + "VALUES ('test-bad-status', 'T', 'a', 'E', 't', '{}'::jsonb, ?)",
                    status);
            throw new AssertionError("expected the status CHECK constraint to reject '" + status + "'");
        } catch (org.springframework.dao.DataIntegrityViolationException expected) {
            assertNotNull(expected.getMessage());
        } finally {
            jdbcTemplate.update("DELETE FROM outbox_event WHERE id = 'test-bad-status'");
        }
    }

    @Test
    void nativeClaimQueryIsAcceptedByPostgres() {
        // This is the real proof: the query uses FOR UPDATE SKIP LOCKED inside a subquery, which the
        // database must accept. A syntax or locking error would only surface here.
        //
        // Deliberately NOT @Transactional: the claim must run in its own committed transaction, as
        // it does in production. Wrapping the test in a transaction would let the claim join an
        // uncommitted one and hide the result from the assertions below.
        //
        // The table is cleared first because the claim query takes a bounded, ordered batch: rows
        // left behind by another test would otherwise be claimed ahead of this one and the
        // assertion would depend on execution order.
        jdbcTemplate.update("DELETE FROM outbox_event");
        jdbcTemplate.update(
                "INSERT INTO outbox_event (id, aggregate_type, aggregate_id, event_type, topic, payload, status, next_attempt_at) "
                        + "VALUES ('test-claim-1', 'T', 'a', 'E', 'insight.events', '{}'::jsonb, 'PENDING', CURRENT_TIMESTAMP)");

        // Called through the transactional bean, exactly as the scheduler calls it, so this exercises
        // the real proxied path rather than a self-invocation that would bypass @Transactional.
        //
        // Retried briefly, because FOR UPDATE SKIP LOCKED deliberately skips a row another
        // transaction holds a lock on — a real poller simply picks it up on the next tick, so a
        // single attempt cannot distinguish "locked right now" from "query is broken". The
        // assertions below still require the claim to succeed.
        boolean claimed = false;
        for (int attempt = 0; attempt < 20 && !claimed; attempt++) {
            transactions.claimBatch("test-owner", java.time.Instant.now(),
                    java.time.Instant.now().minusSeconds(120), 1000);
            String current = jdbcTemplate.queryForObject(
                    "SELECT status FROM outbox_event WHERE id = 'test-claim-1'", String.class);
            claimed = "IN_PROGRESS".equals(current);
            if (!claimed) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }

        // Assert on this row specifically rather than only the aggregate count.
        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM outbox_event WHERE id = 'test-claim-1'", String.class);
        assertEquals("IN_PROGRESS", status,
                "the native claim query must claim a due PENDING row");
        String owner = jdbcTemplate.queryForObject(
                "SELECT claimed_by FROM outbox_event WHERE id = 'test-claim-1'", String.class);
        assertEquals("test-owner", owner);

        jdbcTemplate.update("DELETE FROM outbox_event WHERE id = 'test-claim-1'");
    }

    @Test
    void aClaimedRowIsNotReclaimedWhileItsLeaseIsValid() {
        // Clear the table: the claim query takes a LIMIT over all due rows, so a leftover
        // IN_PROGRESS row from another test would be claimed instead and mask this assertion.
        jdbcTemplate.update("DELETE FROM outbox_event");
        jdbcTemplate.update(
                "INSERT INTO outbox_event (id, aggregate_type, aggregate_id, event_type, topic, payload, status, claimed_by, claimed_at) "
                        + "VALUES ('test-lease-1', 'T', 'a', 'E', 'insight.events', '{}'::jsonb, 'IN_PROGRESS', 'other-owner', CURRENT_TIMESTAMP)");

        // Lease cutoff is well in the past, so a freshly claimed row must NOT be stolen.
        int claimed = transactions.claimBatch("second-owner", java.time.Instant.now(),
                java.time.Instant.now().minusSeconds(120), 10);
        assertEquals(0, claimed, "a live lease must not be reclaimed by another poller");

        // With an expired lease it becomes claimable again, which is how a crashed poller recovers.
        int reclaimed = transactions.claimBatch("second-owner", java.time.Instant.now(),
                java.time.Instant.now().plusSeconds(120), 10);
        assertTrue(reclaimed >= 1, "an expired lease must be reclaimable");

        jdbcTemplate.update("DELETE FROM outbox_event WHERE id = 'test-lease-1'");
    }
}
