-- =============================================================================
-- V3: Drop foreign key constraints on provider_logs audit table
-- =============================================================================
-- Provider audit logs record raw outbound provider API calls and inbound webhooks.
-- They are logged in an isolated transaction (Propagation.REQUIRES_NEW) to ensure
-- audit history is captured even if business operations fail or roll back.
--
-- Since provider calls happen mid-transaction before payment_transactions or
-- payment_refunds are committed, foreign key constraints cause FK violations across
-- separate database connections. Removing the FK constraints allows independent
-- audit logging while preserving the indexed lookup columns.
-- =============================================================================

ALTER TABLE provider_logs
    DROP CONSTRAINT IF EXISTS provider_logs_transaction_id_fkey,
    DROP CONSTRAINT IF EXISTS provider_logs_refund_id_fkey;
