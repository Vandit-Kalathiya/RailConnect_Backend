-- Transactional inbox for insight-service (10 - Event Reliability, Transactional Outbox & Replay).
--
-- Problem this solves: idempotency was recorded in Redis, which is not transactional with the
-- PostgreSQL projection writes. A crash between committing the projection and marking the event
-- (or the reverse) either reprocessed the event or dropped it, and no amount of retry policy could
-- fix that because the two stores cannot commit together. Recording the processed event in the same
-- database as the projections lets both commit in one transaction.
--
-- Redis is still consulted first as a fast path; this table is the authority.

CREATE TABLE IF NOT EXISTS processed_event (
    -- The event's own id when the producer supplies one, otherwise topic:partition:offset.
    event_id       VARCHAR(200) PRIMARY KEY,
    topic          VARCHAR(120) NOT NULL,
    event_type     VARCHAR(60),
    -- Consumer group, so the same event can be processed by a different group without collision.
    consumer_group VARCHAR(120) NOT NULL,
    partition_id   INT,
    offset_id      BIGINT,
    processed_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_processed_event_processed_at ON processed_event (processed_at DESC);
CREATE INDEX IF NOT EXISTS idx_processed_event_topic ON processed_event (topic, processed_at DESC);

-- Failure record for events that exhausted their retries and were dead-lettered. Kept separate from
-- the outbox's event_failure (which is about publishing) because this is about consumption.
CREATE TABLE IF NOT EXISTS consumed_event_failure (
    id             VARCHAR(36)  PRIMARY KEY,
    event_id       VARCHAR(200),
    topic          VARCHAR(120) NOT NULL,
    partition_id   INT,
    offset_id      BIGINT,
    error_message  VARCHAR(2000),
    attempts       INT          NOT NULL DEFAULT 0,
    replayed_at    TIMESTAMP,
    replayed_by    VARCHAR(64),
    created_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_consumed_event_failure_unreplayed
    ON consumed_event_failure (created_at DESC)
    WHERE replayed_at IS NULL;
