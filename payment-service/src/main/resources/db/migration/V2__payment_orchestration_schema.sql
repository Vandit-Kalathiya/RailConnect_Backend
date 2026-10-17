-- =============================================================================
-- V2: Payment Orchestration & Refund Service — Production Schema
-- =============================================================================
-- Replaces the V1 skeleton schema (payments, refunds, payment_webhooks) with
-- the full production-grade schema that supports:
--   - Optimistic locking (version column)
--   - Full 9-state payment lifecycle
--   - Partial refund accumulation (captured_amount / refunded_amount)
--   - Provider-agnostic design (no Razorpay/Stripe-specific columns)
--   - Webhook deduplication (UNIQUE(provider, provider_event_id))
--   - Transactional outbox for reliable Kafka event publishing
--   - Structured provider audit logs (JSONB)
-- =============================================================================

-- Drop old V1 tables (safe — only skeleton data existed)
DROP TABLE IF EXISTS payment_webhooks CASCADE;
DROP TABLE IF EXISTS refunds CASCADE;
DROP TABLE IF EXISTS payments CASCADE;

-- =============================================================================
-- payment_transactions
-- Core ledger table. One row per payment attempt.
-- =============================================================================
CREATE TABLE payment_transactions (
    id                     VARCHAR(36)      PRIMARY KEY,
    booking_id             VARCHAR(36)      NOT NULL,
    pnr                    VARCHAR(20),
    user_id                VARCHAR(36),
    provider               VARCHAR(30)      NOT NULL,                         -- 'razorpay' | 'stripe'
    provider_transaction_id VARCHAR(200)    UNIQUE,                           -- Provider's order/intent ID
    status                 VARCHAR(30)      NOT NULL,                         -- PaymentStatus enum
    amount                 DECIMAL(12, 2)   NOT NULL CHECK (amount > 0),
    captured_amount        DECIMAL(12, 2)   NOT NULL DEFAULT 0 CHECK (captured_amount >= 0),
    refunded_amount        DECIMAL(12, 2)   NOT NULL DEFAULT 0 CHECK (refunded_amount >= 0),
    currency               VARCHAR(10)      NOT NULL DEFAULT 'INR',
    payment_method_type    VARCHAR(30),                                       -- PaymentMethodType enum
    idempotency_key        VARCHAR(200)     UNIQUE,
    created_at             TIMESTAMPTZ      NOT NULL DEFAULT NOW(),
    updated_at             TIMESTAMPTZ      NOT NULL DEFAULT NOW(),
    version                INTEGER          NOT NULL DEFAULT 0,               -- Optimistic lock
    -- Financial invariant: refunded <= captured <= amount (enforced in app layer + DB)
    CONSTRAINT chk_refunded_lte_captured CHECK (refunded_amount <= captured_amount),
    CONSTRAINT chk_captured_lte_amount   CHECK (captured_amount <= amount)
);

CREATE INDEX idx_pt_booking_id           ON payment_transactions(booking_id);
CREATE INDEX idx_pt_status               ON payment_transactions(status);
CREATE INDEX idx_pt_created_at           ON payment_transactions(created_at);
CREATE INDEX idx_pt_provider             ON payment_transactions(provider);
CREATE INDEX idx_pt_pnr                  ON payment_transactions(pnr) WHERE pnr IS NOT NULL;

-- =============================================================================
-- payment_refunds
-- One row per refund request. Parent transaction can have many refunds.
-- Transaction.refundedAmount only increments when a refund reaches REFUND_COMPLETED.
-- =============================================================================
CREATE TABLE payment_refunds (
    id                  VARCHAR(36)      PRIMARY KEY,
    transaction_id      VARCHAR(36)      NOT NULL REFERENCES payment_transactions(id) ON DELETE RESTRICT,
    amount              DECIMAL(12, 2)   NOT NULL CHECK (amount > 0),
    status              VARCHAR(30)      NOT NULL,                            -- RefundStatus enum
    reason              VARCHAR(500),
    provider_refund_id  VARCHAR(200)     UNIQUE,                             -- Provider's refund ID (nullable until confirmed)
    idempotency_key     VARCHAR(200)     UNIQUE,
    actor               VARCHAR(200),                                        -- SYSTEM_WEBHOOK_CONSUMER | BOOKING_SERVICE | ADMIN:<userId>
    requested_at        TIMESTAMPTZ      NOT NULL DEFAULT NOW(),
    completed_at        TIMESTAMPTZ
);

CREATE INDEX idx_pr_transaction_id      ON payment_refunds(transaction_id);
CREATE INDEX idx_pr_status              ON payment_refunds(status);
CREATE INDEX idx_pr_requested_at        ON payment_refunds(requested_at);

-- =============================================================================
-- webhook_events
-- Every inbound webhook from every provider. Deduplication by (provider, provider_event_id).
-- The UNIQUE constraint is the financial correctness mechanism — not just an optimization.
-- =============================================================================
CREATE TABLE webhook_events (
    id                  VARCHAR(36)      PRIMARY KEY,
    provider            VARCHAR(30)      NOT NULL,
    provider_event_id   VARCHAR(200)     NOT NULL,
    event_type          VARCHAR(100)     NOT NULL,
    raw_payload         JSONB            NOT NULL,
    signature_valid     BOOLEAN          NOT NULL DEFAULT FALSE,
    processed           BOOLEAN          NOT NULL DEFAULT FALSE,
    received_at         TIMESTAMPTZ      NOT NULL DEFAULT NOW(),
    processed_at        TIMESTAMPTZ,
    failure_reason      VARCHAR(1000),
    CONSTRAINT uq_webhook_provider_event UNIQUE (provider, provider_event_id)
);

CREATE INDEX idx_we_provider            ON webhook_events(provider);
CREATE INDEX idx_we_processed           ON webhook_events(processed);
CREATE INDEX idx_we_received_at         ON webhook_events(received_at);

-- =============================================================================
-- provider_logs
-- Structured audit log of every outbound/inbound provider API call.
-- Payloads are sanitized (no PAN/CVV) before storage.
-- =============================================================================
CREATE TABLE provider_logs (
    id                  VARCHAR(36)      PRIMARY KEY,
    transaction_id      VARCHAR(36)      REFERENCES payment_transactions(id) ON DELETE SET NULL,
    refund_id           VARCHAR(36)      REFERENCES payment_refunds(id) ON DELETE SET NULL,
    direction           VARCHAR(10)      NOT NULL,                           -- 'OUTBOUND' | 'INBOUND'
    provider            VARCHAR(30)      NOT NULL,
    operation           VARCHAR(100)     NOT NULL,                           -- e.g. 'initiatePayment', 'refundPayment'
    request_payload     JSONB,
    response_payload    JSONB,
    http_status         INTEGER,
    duration_ms         BIGINT,
    correlation_id      VARCHAR(100),
    occurred_at         TIMESTAMPTZ      NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_pl_transaction_id      ON provider_logs(transaction_id) WHERE transaction_id IS NOT NULL;
CREATE INDEX idx_pl_refund_id           ON provider_logs(refund_id) WHERE refund_id IS NOT NULL;
CREATE INDEX idx_pl_occurred_at         ON provider_logs(occurred_at);
CREATE INDEX idx_pl_provider            ON provider_logs(provider);

-- =============================================================================
-- payment_outbox
-- Transactional outbox — financial state changes + outbox event are committed
-- in a single DB transaction. A scheduler publishes to Kafka asynchronously.
-- This prevents the DB/Kafka dual-write problem.
-- =============================================================================
CREATE TABLE payment_outbox (
    id              VARCHAR(36)      PRIMARY KEY,
    aggregate_type  VARCHAR(50)      NOT NULL,                               -- 'PaymentTransaction' | 'PaymentRefund'
    aggregate_id    VARCHAR(36)      NOT NULL,
    event_type      VARCHAR(100)     NOT NULL,
    payload         JSONB            NOT NULL,
    created_at      TIMESTAMPTZ      NOT NULL DEFAULT NOW(),
    published_at    TIMESTAMPTZ,
    attempt_count   INTEGER          NOT NULL DEFAULT 0
);

CREATE INDEX idx_po_unpublished         ON payment_outbox(created_at) WHERE published_at IS NULL;
CREATE INDEX idx_po_aggregate           ON payment_outbox(aggregate_id);
