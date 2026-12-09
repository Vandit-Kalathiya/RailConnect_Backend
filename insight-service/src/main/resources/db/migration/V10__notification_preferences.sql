-- Notification preferences and delivery decisions (T18 / Notion Feature 13).
--
-- Preferences live here as the engagement-side record of what a user consented to, including the
-- consent version. The authoritative identity store remains user-service; this table holds the
-- engagement-specific settings (topics, quiet hours) that user-service does not model.

CREATE TABLE IF NOT EXISTS notification_preference (
    user_id            VARCHAR(36) PRIMARY KEY,
    -- Master switch. Absence of a row is NOT treated as consent; see the service's default handling.
    recommendations_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    -- Comma-separated TriggerType names the user opted out of. Stored as text so adding a new trigger
    -- type does not require a migration.
    opted_out_categories    VARCHAR(500),
    preferred_channel  VARCHAR(20) NOT NULL DEFAULT 'IN_APP',
    push_enabled       BOOLEAN NOT NULL DEFAULT TRUE,
    email_enabled      BOOLEAN NOT NULL DEFAULT TRUE,
    sms_enabled        BOOLEAN NOT NULL DEFAULT FALSE,
    -- Quiet hours: local wall-clock times plus the zone, so the window survives DST changes.
    quiet_hours_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    quiet_start        TIME,
    quiet_end          TIME,
    quiet_zone         VARCHAR(60),
    quiet_days         VARCHAR(30),
    -- The version of the consent text the user agreed to. Recorded so a material change to what
    -- consent covers can be detected rather than assumed to have been accepted.
    consent_version    VARCHAR(20),
    updated_at         TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Every suppression decision is persisted with its reason, so "why did this user not get this
-- message?" is answerable after the fact instead of requiring a re-run.
CREATE TABLE IF NOT EXISTS delivery_decision (
    id            VARCHAR(36) PRIMARY KEY,
    user_id       VARCHAR(36) NOT NULL,
    category      VARCHAR(40) NOT NULL,
    channel       VARCHAR(20),
    -- APPROVED or SUPPRESSED.
    outcome       VARCHAR(20) NOT NULL,
    -- QUIET_HOURS / FREQUENCY_CAPPED / DEDUPLICATED / OPTED_OUT / NO_PREFERENCES / NO_CHANNEL.
    suppression_reason VARCHAR(40),
    severity      VARCHAR(20) NOT NULL,
    decided_at    TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_decision_outcome CHECK (outcome IN ('APPROVED', 'SUPPRESSED'))
);

CREATE INDEX IF NOT EXISTS idx_delivery_decision_user
    ON delivery_decision (user_id, decided_at DESC);
CREATE INDEX IF NOT EXISTS idx_delivery_decision_suppressed
    ON delivery_decision (suppression_reason, decided_at DESC);
