-- Smart Journey Timeline projection (T16 / Notion Feature 12).
--
-- A forward-only projection of journey milestones. The timeline is *derived* from booking and
-- disruption events rather than authored, so it can be rebuilt from source at any time — which is
-- why the projection carries the event version it was built from and why a rebuild is a supported
-- operation rather than a manual repair.

CREATE TABLE IF NOT EXISTS journey_timeline_item (
    id                VARCHAR(36)  PRIMARY KEY,
    journey_id        VARCHAR(36)  NOT NULL,
    -- Denormalised owner, so an owner-scoped read does not need to join back to booking-service.
    user_id           VARCHAR(36),
    -- Bounded milestone vocabulary; a caller cannot invent a milestone.
    milestone         VARCHAR(40)  NOT NULL,
    -- SCHEDULED / ACTUAL / ESTIMATED — the blueprint's rule is that an estimate is never presented
    -- as an actual, so the kind travels with the item.
    time_kind         VARCHAR(20)  NOT NULL,
    -- Always stored in UTC; IST presentation is a rendering concern, not a storage one.
    occurred_at       TIMESTAMP    NOT NULL,
    station_code      VARCHAR(10),
    platform          VARCHAR(10),
    description       VARCHAR(500),
    source            VARCHAR(80)  NOT NULL,
    source_as_of      TIMESTAMP,
    -- Monotonic guard: an event with a lower version than what this journey has already applied
    -- must not regress the projection. This is what makes out-of-order delivery safe.
    aggregate_version BIGINT       NOT NULL,
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_timeline_time_kind CHECK (time_kind IN ('SCHEDULED', 'ACTUAL', 'ESTIMATED'))
);

-- One row per (journey, milestone): the projection shows the current state of each milestone, so a
-- repeated or out-of-order event updates the existing row rather than appending a duplicate.
CREATE UNIQUE INDEX IF NOT EXISTS uq_timeline_journey_milestone
    ON journey_timeline_item (journey_id, milestone);

-- Drives the ordered read and the sinceVersion incremental fetch.
CREATE INDEX IF NOT EXISTS idx_timeline_journey_version
    ON journey_timeline_item (journey_id, occurred_at, aggregate_version);
CREATE INDEX IF NOT EXISTS idx_timeline_user ON journey_timeline_item (user_id, occurred_at DESC);

-- Tracks how far each journey's projection has been advanced, so an out-of-order event can be
-- rejected by comparison rather than by inspecting every milestone row.
CREATE TABLE IF NOT EXISTS journey_timeline_cursor (
    journey_id        VARCHAR(36) PRIMARY KEY,
    user_id           VARCHAR(36),
    aggregate_version BIGINT      NOT NULL,
    last_event_id     VARCHAR(200),
    updated_at        TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);
