-- Accessibility profiles and station attribute requirements (T24 / Notion Feature 14).
--
-- Two distinct concerns, deliberately in separate tables:
--   1. What a passenger needs (their profile). Opt-in, editable, deletable, and NEVER inferred.
--   2. What a station actually provides (verified attributes). Missing data must evaluate to
--      UNKNOWN, never to PASS - a passenger who needs step-free access must not be told a route is
--      suitable because nobody recorded that it is not.

CREATE TABLE IF NOT EXISTS accessibility_profile (
    user_id                    VARCHAR(36) PRIMARY KEY,
    -- Each need is explicitly set by the passenger. A NULL is "not stated", which is different from
    -- false: treating an unstated need as "does not need it" would silently omit assistance.
    step_free_required         BOOLEAN,
    wheelchair_space_required  BOOLEAN,
    assistance_required        BOOLEAN,
    low_vision_support         BOOLEAN,
    hearing_support            BOOLEAN,
    -- Free-text notes the passenger chooses to provide, shown to staff on a handoff.
    notes                      VARCHAR(500),
    -- Consent to use this profile at all. Absent consent means the profile is not applied.
    consent_granted            BOOLEAN NOT NULL DEFAULT FALSE,
    consent_version            VARCHAR(20),
    created_at                 TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                 TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Verified station accessibility attributes. Provenance and validity travel with each row for the
-- same reason as station_facility: an unverified or expired attribute must not be presented as fact.
CREATE TABLE IF NOT EXISTS station_accessibility_attribute (
    id             VARCHAR(36) PRIMARY KEY,
    station_code   VARCHAR(10) NOT NULL,
    -- STEP_FREE_ACCESS / WHEELCHAIR_SPACE / TACTILE_PAVING / BRAILLE_SIGNAGE / AUDIO_ANNOUNCEMENT /
    -- VISUAL_DISPLAY / ASSISTANCE_DESK / ACCESSIBLE_RESTROOM / LOW_PLATFORM_VEHICLE.
    attribute      VARCHAR(40) NOT NULL,
    -- PRESENT / ABSENT. Deliberately no "UNKNOWN" value: an unknown attribute is the ABSENCE of a
    -- row, which keeps "we have no data" from being confused with a recorded finding.
    availability   VARCHAR(20) NOT NULL,
    source         VARCHAR(80) NOT NULL,
    owner          VARCHAR(80),
    verified_at    TIMESTAMP,
    valid_from     TIMESTAMP,
    valid_to       TIMESTAMP,
    created_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_attr_availability CHECK (availability IN ('PRESENT', 'ABSENT'))
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_station_accessibility_attribute
    ON station_accessibility_attribute (station_code, attribute);
CREATE INDEX IF NOT EXISTS idx_station_accessibility_station
    ON station_accessibility_attribute (station_code);
