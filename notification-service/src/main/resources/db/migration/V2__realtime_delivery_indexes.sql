-- Real-time delivery support: composite index for reconnect gap recovery.
--
-- The client calls GET /api/v1/notifications/sync?since=<cursor> after every WebSocket
-- (re)connect to fetch notifications published while it was offline. That query filters on
-- (user_id, created_at) and orders by created_at.
--
-- V1 created only idx_notifications_user(user_id). With that index alone PostgreSQL still has
-- to fetch every row for the user and sort them, so catch-up cost grows with total history
-- rather than with the size of the gap. Since this endpoint is hit on every reconnect across
-- every client, the composite index is the difference between a bounded index range scan and
-- a per-reconnect sort of the user's entire notification history.
--
-- Column order matters: user_id is the equality predicate (leading), created_at is the range
-- predicate and sort key (trailing). Reversing them would make the index unusable for this query.
CREATE INDEX IF NOT EXISTS idx_notifications_user_created_at
    ON notifications(user_id, created_at DESC);

-- The unread-count badge is read on every inbox open and after every delivery.
-- A partial index keeps it small: only unread rows are indexed.
CREATE INDEX IF NOT EXISTS idx_notifications_user_unread
    ON notifications(user_id)
    WHERE is_read = FALSE;
