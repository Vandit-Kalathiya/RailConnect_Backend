-- Disruption intelligence (T17 / Notion Feature 02).
--
-- A disruption case is a versioned operational record of something that happened to a train, plus an
-- assessment of which passengers it affects. The blueprint's rule is that a case is only raised on
-- evidence from an authoritative source, and that the evidence's freshness is recorded so a stale
-- observation cannot be presented as current.

CREATE TABLE IF NOT EXISTS disruption_case (
    id                VARCHAR(36)  PRIMARY KEY,
    -- Deduplication key: (source_event_id, payload_hash, observed_at). The same underlying event
    -- delivered twice must not raise two cases, and a genuinely new observation at a later time must.
    source_event_id   VARCHAR(200) NOT NULL,
    payload_hash      VARCHAR(64)  NOT NULL,
    observed_at       TIMESTAMP    NOT NULL,
    train_number      VARCHAR(20)  NOT NULL,
    -- Service date the disruption applies to. Without it, a delay would match every passenger who
    -- ever booked the train rather than the ones travelling today.
    journey_date      DATE,
    -- DELAY / CANCELLATION / DIVERSION / PLATFORM_CHANGE.
    case_type         VARCHAR(30)  NOT NULL,
    severity          VARCHAR(20)  NOT NULL,
    -- Bounded lifecycle. UNKNOWN is a real state: a signal that arrived without enough detail to
    -- assess is recorded as such rather than being guessed at.
    status            VARCHAR(20)  NOT NULL,
    delay_minutes     INT,
    affected_from     VARCHAR(10),
    affected_to       VARCHAR(10),
    description       VARCHAR(500),
    source            VARCHAR(80)  NOT NULL,
    source_as_of      TIMESTAMP,
    -- Monotonic guard so a late-arriving older signal cannot regress the case.
    signal_version    BIGINT       NOT NULL,
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_case_type CHECK (case_type IN ('DELAY', 'CANCELLATION', 'DIVERSION', 'PLATFORM_CHANGE')),
    CONSTRAINT chk_case_status CHECK (status IN ('OPEN', 'MONITORING', 'RESOLVED', 'UNKNOWN'))
);

-- One case per distinct observation of the same source event.
CREATE UNIQUE INDEX IF NOT EXISTS uq_disruption_case_dedupe
    ON disruption_case (source_event_id, payload_hash, observed_at);
CREATE INDEX IF NOT EXISTS idx_disruption_case_train
    ON disruption_case (train_number, journey_date);
CREATE INDEX IF NOT EXISTS idx_disruption_case_status ON disruption_case (status, created_at DESC);

-- The assessment of which bookings a case affects, with the rule version that produced it so a
-- decision can be re-evaluated when the rules change.
CREATE TABLE IF NOT EXISTS impact_assessment (
    id                VARCHAR(36)  PRIMARY KEY,
    case_id           VARCHAR(36)  NOT NULL REFERENCES disruption_case(id) ON DELETE CASCADE,
    journey_id        VARCHAR(36),
    user_id           VARCHAR(36),
    -- IMPACTED / NOT_IMPACTED / UNKNOWN. UNKNOWN is used when the segment cannot be determined,
    -- so an unassessable booking is never silently treated as unaffected.
    impact            VARCHAR(20)  NOT NULL,
    reason            VARCHAR(200),
    rule_version      VARCHAR(40)  NOT NULL,
    -- JSON array of the evidence used, so a decision is explainable after the fact.
    evidence_refs     JSONB,
    source_freshness  VARCHAR(20),
    assessed_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_impact CHECK (impact IN ('IMPACTED', 'NOT_IMPACTED', 'UNKNOWN'))
);

CREATE INDEX IF NOT EXISTS idx_impact_case ON impact_assessment (case_id);
CREATE INDEX IF NOT EXISTS idx_impact_journey ON impact_assessment (journey_id);

-- Signals that could not be interpreted. Quarantined rather than dropped, so a malformed producer
-- is discoverable instead of silently reducing coverage.
CREATE TABLE IF NOT EXISTS quarantined_signal (
    id             VARCHAR(36)  PRIMARY KEY,
    topic          VARCHAR(120) NOT NULL,
    reason         VARCHAR(300) NOT NULL,
    raw_payload    VARCHAR(4000),
    partition_id   INT,
    offset_id      BIGINT,
    created_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_quarantined_signal_created ON quarantined_signal (created_at DESC);
