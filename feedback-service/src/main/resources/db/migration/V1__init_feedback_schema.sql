-- Initial Flyway schema for Feedback Service

CREATE TABLE IF NOT EXISTS reviews (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    booking_id VARCHAR(36),
    train_id VARCHAR(36) NOT NULL,
    overall_rating INT NOT NULL,
    punctuality_rating INT,
    cleanliness_rating INT,
    food_rating INT,
    staff_rating INT,
    title VARCHAR(255),
    comment TEXT,
    sentiment VARCHAR(20),
    moderation_status VARCHAR(30) DEFAULT 'APPROVED',
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_reviews_train ON reviews(train_id);
CREATE INDEX IF NOT EXISTS idx_reviews_user ON reviews(user_id);
CREATE INDEX IF NOT EXISTS idx_reviews_status ON reviews(moderation_status);
