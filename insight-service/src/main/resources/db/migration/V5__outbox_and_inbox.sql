-- Transactional outbox for insight-service (10 - Event Reliability, Transactional Outbox & Replay).
--
-- Problem this solves: InsightEventProducer published to Kafka fire-and-forget and swallowed
-- failures, so an event could be lost whenever Kafka was unavailable or the process died between a
-- business commit and the publish. Writing the event to this table in the same transaction as the
-- business change makes the intent to publish durable; a background poller then delivers it, with
-- retries and a terminal failure record for operator replay.

CREATE TABLE IF NOT EXISTS outbox_event (
    id                VARCHAR(36)  PRIMARY KEY,
    aggregate_type    VARCHAR(60)  NOT NULL,
    aggregate_id      VARCHAR(64)  NOT NULL,
    event_type        VARCHAR(60)  NOT NULL,
    topic             VARCHAR(120) NOT NULL,
    payload           JSONB        NOT NULL,
    correlation_id    VARCHAR(64),
    -- Lifecycle: PENDING -> IN_PROGRESS (leased) -> PUBLISHED | FAILED.
    status            VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    attempts          INT          NOT NULL DEFAULT 0,
    -- Lease ownership, so a crashed poller's claim can be reclaimed rather than blocking the row.
    claimed_by        VARCHAR(120),
    claimed_at        TIMESTAMP,
    next_attempt_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_error        VARCHAR(1000),
    published_at      TIMESTAMP,
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_outbox_status CHECK (status IN ('PENDING', 'IN_PROGRESS', 'PUBLISHED', 'FAILED'))
);

-- Drives the poller's claim query: oldest due, not-yet-published rows.
CREATE INDEX IF NOT EXISTS idx_outbox_claimable
    ON outbox_event (next_attempt_at, created_at)
    WHERE status IN ('PENDING', 'IN_PROGRESS');

-- Supports operational queries and replay selection by aggregate.
CREATE INDEX IF NOT EXISTS idx_outbox_aggregate ON outbox_event (aggregate_type, aggregate_id);
CREATE INDEX IF NOT EXISTS idx_outbox_status ON outbox_event (status, created_at DESC);

-- Terminal failures are recorded separately so the outbox table stays small and hot, while the
-- full failure history (including every attempt's error) remains available for diagnosis.
CREATE TABLE IF NOT EXISTS event_failure (
    id             VARCHAR(36)  PRIMARY KEY,
    outbox_event_id VARCHAR(36),
    topic          VARCHAR(120) NOT NULL,
    event_type     VARCHAR(60)  NOT NULL,
    aggregate_id   VARCHAR(64),
    payload        JSONB        NOT NULL,
    error_message  VARCHAR(2000),
    attempts       INT          NOT NULL DEFAULT 0,
    -- Set when an operator replays this failure; NULL means not yet replayed.
    replayed_at    TIMESTAMP,
    replayed_by    VARCHAR(64),
    created_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_event_failure_unreplayed
    ON event_failure (created_at DESC)
    WHERE replayed_at IS NULL;

-- Audit trail for operator-initiated replays. Replay republishes historical events, so who did it,
-- when, and what the outcome was must be recorded independently of application logs.
CREATE TABLE IF NOT EXISTS replay_job (
    id             VARCHAR(36)  PRIMARY KEY,
    requested_by   VARCHAR(64)  NOT NULL,
    correlation_id VARCHAR(64),
    -- Scope of the replay: a single failure, a topic, or a time window.
    scope          VARCHAR(20)  NOT NULL,
    scope_value    VARCHAR(200),
    from_time      TIMESTAMP,
    to_time        TIMESTAMP,
    -- Lifecycle: REQUESTED -> RUNNING -> COMPLETED | FAILED.
    status         VARCHAR(20)  NOT NULL DEFAULT 'REQUESTED',
    events_matched INT          NOT NULL DEFAULT 0,
    events_replayed INT         NOT NULL DEFAULT 0,
    error_message  VARCHAR(2000),
    started_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at   TIMESTAMP,
    CONSTRAINT chk_replay_scope CHECK (scope IN ('FAILURE', 'TOPIC', 'WINDOW')),
    CONSTRAINT chk_replay_status CHECK (status IN ('REQUESTED', 'RUNNING', 'COMPLETED', 'FAILED'))
);

CREATE INDEX IF NOT EXISTS idx_replay_job_requested ON replay_job (requested_by, started_at DESC);
