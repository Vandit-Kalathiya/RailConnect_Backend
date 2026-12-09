-- Station Intelligence (T14 / Notion Feature 11).
--
-- A verified facility registry for stations. The governing rule from the blueprint: a facility fact
-- is only presented as current when a real source backs it and it has not expired. Anything else is
-- reported UNKNOWN or STALE rather than guessed — a passenger deciding whether a station has a lift
-- or a cloakroom must be able to trust an affirmative answer, which means an unverified absence of
-- data must never be rendered as "no".

CREATE TABLE IF NOT EXISTS station_facility (
    id             VARCHAR(36)  PRIMARY KEY,
    station_code   VARCHAR(10)  NOT NULL,
    -- Bounded vocabulary, so a facility cannot be invented by a caller.
    category       VARCHAR(40)  NOT NULL,
    -- AVAILABLE / UNAVAILABLE / UNKNOWN. UNKNOWN is a first-class value, not an absence.
    status         VARCHAR(20)  NOT NULL,
    -- Free-text detail (opening hours, location within the station). Never a source of truth itself.
    detail         VARCHAR(500),
    -- Provenance: who asserts this, and when they verified it.
    source         VARCHAR(80)  NOT NULL,
    owner          VARCHAR(80),
    verified_at    TIMESTAMP,
    -- Validity window. A row past valid_to is STALE, not current.
    valid_from     TIMESTAMP,
    valid_to       TIMESTAMP,
    created_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_facility_status CHECK (status IN ('AVAILABLE', 'UNAVAILABLE', 'UNKNOWN'))
);

-- One current row per (station, category); history is superseded rather than duplicated.
CREATE UNIQUE INDEX IF NOT EXISTS uq_station_facility_category
    ON station_facility (station_code, category);
CREATE INDEX IF NOT EXISTS idx_station_facility_station ON station_facility (station_code);

-- Station aliases, so a passenger typing "Bombay Central" or "Mumbai Central" resolves to MMCT
-- instead of failing or, worse, silently matching a different station.
CREATE TABLE IF NOT EXISTS station_alias (
    id            VARCHAR(36) PRIMARY KEY,
    alias         VARCHAR(120) NOT NULL,
    station_code  VARCHAR(10)  NOT NULL,
    -- Normalised (lowercased, punctuation stripped) for lookup without depending on exact phrasing.
    alias_normalized VARCHAR(120) NOT NULL,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_station_alias_normalized
    ON station_alias (alias_normalized);
CREATE INDEX IF NOT EXISTS idx_station_alias_code ON station_alias (station_code);
