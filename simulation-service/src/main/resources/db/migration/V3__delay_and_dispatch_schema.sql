-- =========================================================================
-- RailConnect Simulation Platform - Flyway V3 Delay & Dispatch Schema
-- =========================================================================

-- 1. Delay Events (Traceable delay history: primary -> secondary -> cascading)
CREATE TABLE IF NOT EXISTS delay_events (
    id UUID PRIMARY KEY,
    simulation_id UUID NOT NULL REFERENCES simulations(id) ON DELETE CASCADE,
    train_operation_id UUID NOT NULL REFERENCES train_operations(id) ON DELETE CASCADE,
    cause VARCHAR(50) NOT NULL,
    start_time TIMESTAMPTZ NOT NULL,
    delay_minutes INT NOT NULL,
    affected_section_id UUID REFERENCES track_sections(id),
    severity VARCHAR(20) NOT NULL DEFAULT 'LOW',
    parent_delay_id UUID REFERENCES delay_events(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_delay_events_sim ON delay_events(simulation_id);
CREATE INDEX IF NOT EXISTS idx_delay_events_operation ON delay_events(train_operation_id);
CREATE INDEX IF NOT EXISTS idx_delay_events_parent ON delay_events(parent_delay_id);

-- 2. Dispatch Decisions (Auditable dispatcher choices during runtime)
CREATE TABLE IF NOT EXISTS dispatch_decisions (
    id UUID PRIMARY KEY,
    simulation_id UUID NOT NULL REFERENCES simulations(id) ON DELETE CASCADE,
    train_operation_id UUID NOT NULL REFERENCES train_operations(id) ON DELETE CASCADE,
    action_type VARCHAR(40) NOT NULL,
    hold_duration_seconds INT,
    assigned_platform_id UUID REFERENCES platforms(id),
    new_priority INT,
    rationale VARCHAR(500),
    actor VARCHAR(50) NOT NULL DEFAULT 'DISPATCHER',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_dispatch_decisions_sim ON dispatch_decisions(simulation_id);
CREATE INDEX IF NOT EXISTS idx_dispatch_decisions_operation ON dispatch_decisions(train_operation_id);
