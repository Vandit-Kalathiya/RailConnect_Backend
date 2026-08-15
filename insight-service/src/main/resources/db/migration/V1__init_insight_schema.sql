-- Initial Flyway schema for Insight Service

CREATE TABLE IF NOT EXISTS chat_conversations (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    title VARCHAR(255),
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_chat_conversations_user ON chat_conversations(user_id);

CREATE TABLE IF NOT EXISTS chat_messages (
    id VARCHAR(36) PRIMARY KEY,
    conversation_id VARCHAR(36) NOT NULL REFERENCES chat_conversations(id) ON DELETE CASCADE,
    sender VARCHAR(20) NOT NULL,
    content TEXT NOT NULL,
    tools_called TEXT,
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_chat_messages_conv ON chat_messages(conversation_id);

CREATE TABLE IF NOT EXISTS analytics_snapshots (
    id VARCHAR(36) PRIMARY KEY,
    snapshot_date DATE NOT NULL UNIQUE,
    total_bookings INT NOT NULL,
    total_revenue DECIMAL(12,2) NOT NULL,
    average_occupancy_rate DOUBLE PRECISION NOT NULL,
    cancellation_rate DOUBLE PRECISION NOT NULL,
    top_origin VARCHAR(10),
    top_destination VARCHAR(10),
    created_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS travel_recommendations (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    train_id VARCHAR(36) NOT NULL,
    train_number VARCHAR(10) NOT NULL,
    train_name VARCHAR(255) NOT NULL,
    origin VARCHAR(10) NOT NULL,
    destination VARCHAR(10) NOT NULL,
    match_score DOUBLE PRECISION NOT NULL,
    reason VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_travel_recommendations_user ON travel_recommendations(user_id);
