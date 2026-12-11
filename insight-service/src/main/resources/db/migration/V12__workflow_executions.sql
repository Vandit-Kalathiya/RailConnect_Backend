-- Bounded agentic workflow executions (T22 / Notion Feature 05).
--
-- An agentic workflow runs several model and tool steps toward a goal. Unbounded, that is a cost and
-- safety problem: a loop can spend without limit, call a tool it should not, or repeat a
-- side-effecting step. Every execution is therefore recorded with the budget it ran under and the
-- steps it took, so a run can be audited and a runaway one identified.

CREATE TABLE IF NOT EXISTS workflow_execution (
    id                VARCHAR(36)  PRIMARY KEY,
    -- The registered workflow that ran, and the version of its definition.
    workflow_id       VARCHAR(80)  NOT NULL,
    definition_version VARCHAR(40) NOT NULL,
    user_id           VARCHAR(36),
    correlation_id    VARCHAR(80),
    -- RUNNING / COMPLETED / ABORTED / FAILED. ABORTED means a bound was hit, which is a distinct
    -- outcome from FAILED: the workflow was stopped deliberately, not broken.
    status            VARCHAR(20)  NOT NULL,
    -- Which bound stopped it: STEP_LIMIT / DEADLINE / TOKEN_BUDGET / COST_BUDGET / TOOL_NOT_ALLOWED.
    abort_reason      VARCHAR(40),
    steps_taken       INT          NOT NULL DEFAULT 0,
    tokens_used       BIGINT       NOT NULL DEFAULT 0,
    cost_used_micros  BIGINT       NOT NULL DEFAULT 0,
    -- The bounds this execution ran under, recorded so an audit does not depend on current config.
    max_steps         INT          NOT NULL,
    deadline_ms       BIGINT       NOT NULL,
    token_budget      BIGINT       NOT NULL,
    cost_budget_micros BIGINT      NOT NULL,
    started_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    finished_at       TIMESTAMP,
    CONSTRAINT chk_execution_status CHECK (status IN ('RUNNING', 'COMPLETED', 'ABORTED', 'FAILED'))
);

CREATE INDEX IF NOT EXISTS idx_workflow_execution_user ON workflow_execution (user_id, started_at DESC);
CREATE INDEX IF NOT EXISTS idx_workflow_execution_aborted ON workflow_execution (abort_reason, started_at DESC);

-- One row per step, so a runaway execution is diagnosable rather than just recorded as "aborted".
CREATE TABLE IF NOT EXISTS workflow_step (
    id              VARCHAR(36)  PRIMARY KEY,
    execution_id    VARCHAR(36)  NOT NULL REFERENCES workflow_execution(id) ON DELETE CASCADE,
    step_index      INT          NOT NULL,
    step_type       VARCHAR(20)  NOT NULL,
    name            VARCHAR(120) NOT NULL,
    -- PENDING / SUCCEEDED / FAILED / REJECTED / SKIPPED.
    outcome         VARCHAR(20)  NOT NULL,
    -- Whether this step can change state outside the workflow. Side-effecting steps are not replayed.
    side_effecting  BOOLEAN      NOT NULL DEFAULT FALSE,
    detail          VARCHAR(500),
    started_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    duration_ms     BIGINT,
    CONSTRAINT chk_step_type CHECK (step_type IN ('MODEL', 'TOOL', 'VALIDATION', 'FALLBACK')),
    CONSTRAINT chk_step_outcome CHECK (outcome IN ('PENDING', 'SUCCEEDED', 'FAILED', 'REJECTED', 'SKIPPED'))
);

CREATE INDEX IF NOT EXISTS idx_workflow_step_execution ON workflow_step (execution_id, step_index);
