-- Allow user_id to be NULL for pre-registration or anonymous notifications
-- (e.g., OTP_REQUESTED for a user that has not been provisioned yet).
ALTER TABLE notifications
    ALTER COLUMN user_id DROP NOT NULL;
