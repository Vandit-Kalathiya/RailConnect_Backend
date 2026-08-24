-- User Activity Tracking & Recommendation Trigger Engine (engagement/ module) persistence (10).
-- Supersedes the earlier proactive_insights table from the previous iteration of real-time push.

DROP TABLE IF EXISTS proactive_insights;

CREATE TABLE IF NOT EXISTS trigger_firings (
    id VARCHAR(36) PRIMARY KEY,
    trigger_type VARCHAR(40) NOT NULL,
    user_id VARCHAR(36),
    correlation_id VARCHAR(64),
    event_id VARCHAR(64),
    match_context JSONB NOT NULL,
    fired_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_trigger_firings_user ON trigger_firings(user_id, fired_at DESC);
CREATE INDEX IF NOT EXISTS idx_trigger_firings_type ON trigger_firings(trigger_type, fired_at DESC);

CREATE TABLE IF NOT EXISTS recommendations (
    id VARCHAR(36) PRIMARY KEY,
    trigger_firing_id VARCHAR(36) NOT NULL REFERENCES trigger_firings(id) ON DELETE CASCADE,
    user_id VARCHAR(36),
    candidate_type VARCHAR(60) NOT NULL,
    title VARCHAR(255) NOT NULL,
    body VARCHAR(1000) NOT NULL,
    score DOUBLE PRECISION NOT NULL,
    score_breakdown JSONB NOT NULL,
    category VARCHAR(40) NOT NULL,
    status VARCHAR(20) NOT NULL,
    suppression_reason VARCHAR(40),
    channel_used VARCHAR(20),
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_recommendations_user ON recommendations(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_recommendations_status ON recommendations(status);
CREATE INDEX IF NOT EXISTS idx_recommendations_category ON recommendations(user_id, category, created_at DESC);

CREATE TABLE IF NOT EXISTS feedback_events (
    id VARCHAR(36) PRIMARY KEY,
    recommendation_id VARCHAR(36) NOT NULL REFERENCES recommendations(id) ON DELETE CASCADE,
    type VARCHAR(20) NOT NULL,
    conversion_type VARCHAR(60),
    occurred_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_feedback_events_recommendation ON feedback_events(recommendation_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_feedback_events_dedup ON feedback_events(recommendation_id, type);

CREATE TABLE IF NOT EXISTS experiment_assignments (
    user_id VARCHAR(36) NOT NULL,
    experiment_id VARCHAR(60) NOT NULL,
    variant VARCHAR(40) NOT NULL,
    assigned_at TIMESTAMP NOT NULL,
    PRIMARY KEY (user_id, experiment_id)
);

-- Minimal necessary addition (not in the documented persisted-entity list, but required to make
-- PostJourneyReviewTrigger real rather than fake): tracks confirmed bookings' journey completion
-- so a scheduled sweep can detect "journey passed, no review yet" without inventing a signal.
CREATE TABLE IF NOT EXISTS tracked_bookings (
    booking_reference VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    train_number VARCHAR(10) NOT NULL,
    travel_date DATE,
    confirmed_at TIMESTAMP NOT NULL,
    reviewed BOOLEAN NOT NULL DEFAULT FALSE,
    review_nudge_sent BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE INDEX IF NOT EXISTS idx_tracked_bookings_pending_review
    ON tracked_bookings(travel_date) WHERE NOT reviewed AND NOT review_nudge_sent;
