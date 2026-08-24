-- Durable "inbox" of real-time AI recommendations/suggestions pushed over WebSocket.
-- Lets a user catch up on anything generated while they were offline (GET /api/v1/ai/insights/feed),
-- complementing the instant WebSocket push rather than replacing it.

CREATE TABLE IF NOT EXISTS proactive_insights (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36),
    trigger_type VARCHAR(60) NOT NULL,
    type VARCHAR(30) NOT NULL,
    title VARCHAR(255) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    category VARCHAR(30) NOT NULL,
    severity VARCHAR(20) NOT NULL,
    delivered_realtime BOOLEAN NOT NULL DEFAULT FALSE,
    read_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_proactive_insights_user ON proactive_insights(user_id, created_at DESC);
