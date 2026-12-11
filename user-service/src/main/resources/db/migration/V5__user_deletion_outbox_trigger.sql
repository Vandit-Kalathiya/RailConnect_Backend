-- Outbox table + AFTER DELETE trigger on users so direct SQL deletions
-- (e.g. via psql/pgAdmin) also emit UserDeleted events to downstream services.

CREATE TABLE IF NOT EXISTS user_deletion_outbox (
    id           VARCHAR(36)  PRIMARY KEY,
    user_id      VARCHAR(36)  NOT NULL,
    email        VARCHAR(255),
    deleted_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    processed    BOOLEAN      NOT NULL DEFAULT FALSE,
    processed_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_user_deletion_outbox_unprocessed
    ON user_deletion_outbox (deleted_at ASC)
    WHERE processed = FALSE;

CREATE OR REPLACE FUNCTION fn_record_user_deletion()
RETURNS TRIGGER AS $$
BEGIN
    INSERT INTO user_deletion_outbox (id, user_id, email, deleted_at, processed)
    VALUES (gen_random_uuid()::text, OLD.id, OLD.email, NOW(), FALSE);
    RETURN OLD;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_users_after_delete ON users;

CREATE TRIGGER trg_users_after_delete
    AFTER DELETE ON users
    FOR EACH ROW
    EXECUTE FUNCTION fn_record_user_deletion();
