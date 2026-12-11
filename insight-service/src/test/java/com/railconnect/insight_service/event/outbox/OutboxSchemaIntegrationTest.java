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
import static org.junit.jupiter.api.Assertions.assertNull;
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
                        + "('outbox_event','event_failure','replay_job','processed_event',"
                        + "'consumed_event_failure','station_facility','station_alias',"
                        + "'journey_timeline_item','journey_timeline_cursor',"
                        + "'disruption_case','impact_assessment','quarantined_signal',"
                        + "'notification_preference','delivery_decision',"
                        + "'knowledge_document','knowledge_chunk',"
                        + "'workflow_execution','workflow_step',"
                        + "'accessibility_profile','station_accessibility_attribute')",
                String.class);

        assertTrue(tables.contains("outbox_event"), "outbox_event must exist");
        assertTrue(tables.contains("event_failure"), "event_failure must exist");
        assertTrue(tables.contains("replay_job"), "replay_job must exist");
        assertTrue(tables.contains("processed_event"), "processed_event must exist (V6)");
        assertTrue(tables.contains("consumed_event_failure"), "consumed_event_failure must exist (V6)");
        assertTrue(tables.contains("station_facility"), "station_facility must exist (V7)");
        assertTrue(tables.contains("station_alias"), "station_alias must exist (V7)");
        assertTrue(tables.contains("journey_timeline_item"), "journey_timeline_item must exist (V8)");
        assertTrue(tables.contains("journey_timeline_cursor"), "journey_timeline_cursor must exist (V8)");
        assertTrue(tables.contains("disruption_case"), "disruption_case must exist (V9)");
        assertTrue(tables.contains("impact_assessment"), "impact_assessment must exist (V9)");
        assertTrue(tables.contains("quarantined_signal"), "quarantined_signal must exist (V9)");
        assertTrue(tables.contains("notification_preference"), "notification_preference must exist (V10)");
        assertTrue(tables.contains("delivery_decision"), "delivery_decision must exist (V10)");
        assertTrue(tables.contains("knowledge_document"), "knowledge_document must exist (V11)");
        assertTrue(tables.contains("knowledge_chunk"), "knowledge_chunk must exist (V11)");
        assertTrue(tables.contains("workflow_execution"), "workflow_execution must exist (V12)");
        assertTrue(tables.contains("workflow_step"), "workflow_step must exist (V12)");
        assertTrue(tables.contains("accessibility_profile"), "accessibility_profile must exist (V13)");
        assertTrue(tables.contains("station_accessibility_attribute"),
                "station_accessibility_attribute must exist (V13)");
    }

    @Test
    void theAccessibilityAvailabilityConstraintRejectsAnUnknownValue() {
        // The table deliberately has no UNKNOWN value: "we have no data" is the ABSENCE of a row, so
        // a stored UNKNOWN would blur the distinction the evaluator depends on.
        try {
            jdbcTemplate.update(
                    "INSERT INTO station_accessibility_attribute "
                            + "(id, station_code, attribute, availability, source) "
                            + "VALUES ('saa-bad', 'NDLS', 'STEP_FREE_ACCESS', 'UNKNOWN', 'test')");
            throw new AssertionError("expected the availability CHECK constraint to reject 'UNKNOWN'");
        } catch (org.springframework.dao.DataIntegrityViolationException expected) {
            assertNotNull(expected.getMessage());
        } finally {
            jdbcTemplate.update("DELETE FROM station_accessibility_attribute WHERE id = 'saa-bad'");
        }
    }

    @Test
    void oneAccessibilityAttributePerStationIsEnforced() {
        jdbcTemplate.update("DELETE FROM station_accessibility_attribute WHERE station_code = 'TESTACC'");
        jdbcTemplate.update(
                "INSERT INTO station_accessibility_attribute (id, station_code, attribute, availability, source) "
                        + "VALUES ('saa-1', 'TESTACC', 'STEP_FREE_ACCESS', 'PRESENT', 'test')");

        // Two rows for the same attribute would make the evaluator's answer depend on row order.
        try {
            jdbcTemplate.update(
                    "INSERT INTO station_accessibility_attribute (id, station_code, attribute, availability, source) "
                            + "VALUES ('saa-2', 'TESTACC', 'STEP_FREE_ACCESS', 'ABSENT', 'test')");
            throw new AssertionError("expected the unique index to reject a duplicate attribute");
        } catch (org.springframework.dao.DataIntegrityViolationException expected) {
            assertNotNull(expected.getMessage());
        } finally {
            jdbcTemplate.update("DELETE FROM station_accessibility_attribute WHERE station_code = 'TESTACC'");
        }
    }

    @Test
    void anAccessibilityProfileCanStoreUnstatedNeeds() {
        jdbcTemplate.update("DELETE FROM accessibility_profile WHERE user_id = 'u-null-test'");
        // Every need left NULL: the passenger has stated nothing, which must be storable and must
        // remain distinct from false.
        jdbcTemplate.update(
                "INSERT INTO accessibility_profile (user_id, consent_granted) VALUES ('u-null-test', TRUE)");

        Boolean stepFree = jdbcTemplate.queryForObject(
                "SELECT step_free_required FROM accessibility_profile WHERE user_id = 'u-null-test'",
                Boolean.class);

        assertNull(stepFree, "an unstated need must be NULL, not false");
        jdbcTemplate.update("DELETE FROM accessibility_profile WHERE user_id = 'u-null-test'");
    }

    @Test
    void theKnowledgeStatusConstraintRejectsAnUnknownValue() {
        // A typo would create a document whose status no reader recognises — which would make a
        // withdrawn policy indistinguishable from an active one, the exact failure the registry
        // exists to prevent.
        try {
            jdbcTemplate.update(
                    "INSERT INTO knowledge_document (document_id, owner_team, version, content_hash, status) "
                            + "VALUES ('kd-bad', 'ops', '1.0.0', 'hash', 'PROBABLY')");
            throw new AssertionError("expected the status CHECK constraint to reject 'PROBABLY'");
        } catch (org.springframework.dao.DataIntegrityViolationException expected) {
            assertNotNull(expected.getMessage());
        } finally {
            jdbcTemplate.update("DELETE FROM knowledge_document WHERE document_id = 'kd-bad'");
        }
    }

    @Test
    void theWorkflowExecutionStatusConstraintRejectsAnUnknownValue() {
        try {
            jdbcTemplate.update(
                    "INSERT INTO workflow_execution (id, workflow_id, definition_version, status, "
                            + "max_steps, deadline_ms, token_budget, cost_budget_micros) "
                            + "VALUES ('we-bad', 'w', '1.0.0', 'MAYBE', 1, 1000, 100, 100)");
            throw new AssertionError("expected the status CHECK constraint to reject 'MAYBE'");
        } catch (org.springframework.dao.DataIntegrityViolationException expected) {
            assertNotNull(expected.getMessage());
        } finally {
            jdbcTemplate.update("DELETE FROM workflow_execution WHERE id = 'we-bad'");
        }
    }

    @Test
    void aWorkflowStepRequiresAnExistingExecution() {
        // The foreign key is what stops an orphaned step row: a step with no execution cannot be
        // audited, which defeats the purpose of recording it.
        try {
            jdbcTemplate.update(
                    "INSERT INTO workflow_step (id, execution_id, step_index, step_type, name, outcome) "
                            + "VALUES ('ws-orphan', 'no-such-execution', 0, 'MODEL', 'x', 'SUCCEEDED')");
            throw new AssertionError("expected the foreign key to reject an orphaned step");
        } catch (org.springframework.dao.DataIntegrityViolationException expected) {
            assertNotNull(expected.getMessage());
        }
    }

    @Test
    void theDeliveryDecisionOutcomeConstraintRejectsAnUnknownValue() {
        // The CHECK keeps a typo from creating a decision whose outcome no reader recognises, which
        // would make a suppressed notification indistinguishable from an approved one.
        try {
            jdbcTemplate.update(
                    "INSERT INTO delivery_decision (id, user_id, category, outcome, severity) "
                            + "VALUES ('dd-bad', 'u1', 'DELAY_IMPACT', 'MAYBE', 'STANDARD')");
            throw new AssertionError("expected the outcome CHECK constraint to reject 'MAYBE'");
        } catch (org.springframework.dao.DataIntegrityViolationException expected) {
            assertNotNull(expected.getMessage());
        } finally {
            jdbcTemplate.update("DELETE FROM delivery_decision WHERE id = 'dd-bad'");
        }
    }

    @Test
    void aSuppressionReasonCanBePersisted() {
        // A suppressed decision must record why, so "why did this user not get this?" is answerable.
        jdbcTemplate.update(
                "INSERT INTO delivery_decision (id, user_id, category, outcome, suppression_reason, severity) "
                        + "VALUES ('dd-1', 'u1', 'DELAY_IMPACT', 'SUPPRESSED', 'QUIET_HOURS', 'STANDARD')");

        String reason = jdbcTemplate.queryForObject(
                "SELECT suppression_reason FROM delivery_decision WHERE id = 'dd-1'", String.class);

        assertEquals("QUIET_HOURS", reason);
        jdbcTemplate.update("DELETE FROM delivery_decision WHERE id = 'dd-1'");
    }

    @Test
    void disruptionCaseHasTheExpectedColumns() {
        List<Map<String, Object>> columns = jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_name = 'disruption_case'");
        List<String> names = columns.stream().map(c -> String.valueOf(c.get("column_name"))).toList();

        for (String expected : List.of("id", "source_event_id", "payload_hash", "observed_at",
                "train_number", "journey_date", "case_type", "severity", "status", "delay_minutes",
                "affected_from", "affected_to", "source", "source_as_of", "signal_version")) {
            assertTrue(names.contains(expected), "disruption_case is missing column: " + expected);
        }
    }

    @Test
    void theDisruptionDedupeIndexRejectsTheSameObservationTwice() {
        jdbcTemplate.update("DELETE FROM disruption_case WHERE source_event_id = 'dedupe-test'");
        // A fixed observed_at is essential: CURRENT_TIMESTAMP differs by microseconds between the two
        // inserts, so they would not be the same observation and the index would (correctly) allow both.
        String insert = "INSERT INTO disruption_case (id, source_event_id, payload_hash, observed_at, "
                + "train_number, case_type, severity, status, source, signal_version) "
                + "VALUES (?, 'dedupe-test', 'hash-a', TIMESTAMP '2026-12-09 10:00:00', '12951', 'DELAY', "
                + "'STANDARD', 'OPEN', 'test', 1)";
        jdbcTemplate.update(insert, "dc-1");

        // The same observation delivered twice must not raise two cases.
        try {
            jdbcTemplate.update(insert, "dc-2");
            throw new AssertionError("expected the dedupe index to reject a duplicate observation");
        } catch (org.springframework.dao.DataIntegrityViolationException expected) {
            assertNotNull(expected.getMessage());
        } finally {
            jdbcTemplate.update("DELETE FROM disruption_case WHERE source_event_id = 'dedupe-test'");
        }
    }

    @Test
    void theImpactLevelConstraintRejectsAnUnknownValue() {
        jdbcTemplate.update("DELETE FROM disruption_case WHERE id = 'dc-impact-test'");
        jdbcTemplate.update(
                "INSERT INTO disruption_case (id, source_event_id, payload_hash, observed_at, train_number, "
                        + "case_type, severity, status, source, signal_version) "
                        + "VALUES ('dc-impact-test', 'e-impact', 'h', CURRENT_TIMESTAMP, '12951', 'DELAY', "
                        + "'STANDARD', 'OPEN', 'test', 1)");
        try {
            jdbcTemplate.update(
                    "INSERT INTO impact_assessment (id, case_id, impact, rule_version) "
                            + "VALUES ('ia-bad', 'dc-impact-test', 'PROBABLY', 'test@1.0.0')");
            throw new AssertionError("expected the impact CHECK constraint to reject 'PROBABLY'");
        } catch (org.springframework.dao.DataIntegrityViolationException expected) {
            assertNotNull(expected.getMessage());
        } finally {
            jdbcTemplate.update("DELETE FROM disruption_case WHERE id = 'dc-impact-test'");
        }
    }

    @Test
    void timelineItemHasTheExpectedColumns() {
        List<Map<String, Object>> columns = jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_name = 'journey_timeline_item'");
        List<String> names = columns.stream().map(c -> String.valueOf(c.get("column_name"))).toList();

        for (String expected : List.of("id", "journey_id", "user_id", "milestone", "time_kind",
                "occurred_at", "station_code", "platform", "description", "source", "source_as_of",
                "aggregate_version", "created_at", "updated_at")) {
            assertTrue(names.contains(expected), "journey_timeline_item is missing column: " + expected);
        }
    }

    @Test
    void theTimelineTimeKindConstraintRejectsAnUnknownValue() {
        // The CHECK keeps a typo from creating an item whose kind no renderer understands — which
        // would mean an estimate silently displayed as an actual.
        try {
            jdbcTemplate.update(
                    "INSERT INTO journey_timeline_item (id, journey_id, milestone, time_kind, occurred_at, source, aggregate_version) "
                            + "VALUES ('test-bad-kind', 'j-x', 'DEPARTED', 'PROBABLY', CURRENT_TIMESTAMP, 'test', 1)");
            throw new AssertionError("expected the time_kind CHECK constraint to reject 'PROBABLY'");
        } catch (org.springframework.dao.DataIntegrityViolationException expected) {
            assertNotNull(expected.getMessage());
        } finally {
            jdbcTemplate.update("DELETE FROM journey_timeline_item WHERE id = 'test-bad-kind'");
        }
    }

    @Test
    void oneTimelineRowPerJourneyAndMilestoneIsEnforced() {
        jdbcTemplate.update("DELETE FROM journey_timeline_item WHERE journey_id = 'test-j-unique'");
        jdbcTemplate.update(
                "INSERT INTO journey_timeline_item (id, journey_id, milestone, time_kind, occurred_at, source, aggregate_version) "
                        + "VALUES ('tl-1', 'test-j-unique', 'DEPARTED', 'ACTUAL', CURRENT_TIMESTAMP, 'test', 1)");

        // A duplicate milestone row would show the user the same milestone twice.
        try {
            jdbcTemplate.update(
                    "INSERT INTO journey_timeline_item (id, journey_id, milestone, time_kind, occurred_at, source, aggregate_version) "
                            + "VALUES ('tl-2', 'test-j-unique', 'DEPARTED', 'ACTUAL', CURRENT_TIMESTAMP, 'test', 2)");
            throw new AssertionError("expected the unique index to reject a duplicate milestone row");
        } catch (org.springframework.dao.DataIntegrityViolationException expected) {
            assertNotNull(expected.getMessage());
        } finally {
            jdbcTemplate.update("DELETE FROM journey_timeline_item WHERE journey_id = 'test-j-unique'");
        }
    }

    @Test
    void stationFacilityHasTheExpectedColumns() {
        List<Map<String, Object>> columns = jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_name = 'station_facility'");
        List<String> names = columns.stream().map(c -> String.valueOf(c.get("column_name"))).toList();

        for (String expected : List.of("id", "station_code", "category", "status", "detail", "source",
                "owner", "verified_at", "valid_from", "valid_to", "created_at", "updated_at")) {
            assertTrue(names.contains(expected), "station_facility is missing column: " + expected);
        }
    }

    @Test
    void theFacilityStatusConstraintRejectsAnUnknownValue() {
        // The CHECK constraint is what keeps a typo from creating a row whose status no reader
        // recognises — which would silently become an untrustworthy "no data".
        try {
            jdbcTemplate.update(
                    "INSERT INTO station_facility (id, station_code, category, status, source) "
                            + "VALUES ('test-bad-facility', 'NDLS', 'LIFT', 'PROBABLY', 'test')");
            throw new AssertionError("expected the status CHECK constraint to reject 'PROBABLY'");
        } catch (org.springframework.dao.DataIntegrityViolationException expected) {
            assertNotNull(expected.getMessage());
        } finally {
            jdbcTemplate.update("DELETE FROM station_facility WHERE id = 'test-bad-facility'");
        }
    }

    @Test
    void oneFacilityRowPerStationAndCategoryIsEnforced() {
        jdbcTemplate.update("DELETE FROM station_facility WHERE station_code = 'TESTX'");
        jdbcTemplate.update(
                "INSERT INTO station_facility (id, station_code, category, status, source) "
                        + "VALUES ('uniq-1', 'TESTX', 'LIFT', 'AVAILABLE', 'test')");

        // A second row for the same (station, category) must be rejected: "current" has to be
        // unambiguous, or a reader cannot tell which assertion to trust.
        try {
            jdbcTemplate.update(
                    "INSERT INTO station_facility (id, station_code, category, status, source) "
                            + "VALUES ('uniq-2', 'TESTX', 'LIFT', 'UNAVAILABLE', 'test')");
            throw new AssertionError("expected the unique index to reject a duplicate category row");
        } catch (org.springframework.dao.DataIntegrityViolationException expected) {
            assertNotNull(expected.getMessage());
        } finally {
            jdbcTemplate.update("DELETE FROM station_facility WHERE station_code = 'TESTX'");
        }
    }

    @Test
    void stationAliasNormalisedFormIsUnique() {
        jdbcTemplate.update("DELETE FROM station_alias WHERE station_code = 'TESTY'");
        jdbcTemplate.update(
                "INSERT INTO station_alias (id, alias, station_code, alias_normalized) "
                        + "VALUES ('alias-1', 'Test Station', 'TESTY', 'teststation')");

        // Two aliases normalising to the same key would make resolution ambiguous.
        try {
            jdbcTemplate.update(
                    "INSERT INTO station_alias (id, alias, station_code, alias_normalized) "
                            + "VALUES ('alias-2', 'Test-Station', 'TESTY', 'teststation')");
            throw new AssertionError("expected the unique index to reject a duplicate normalised alias");
        } catch (org.springframework.dao.DataIntegrityViolationException expected) {
            assertNotNull(expected.getMessage());
        } finally {
            jdbcTemplate.update("DELETE FROM station_alias WHERE station_code = 'TESTY'");
        }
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
