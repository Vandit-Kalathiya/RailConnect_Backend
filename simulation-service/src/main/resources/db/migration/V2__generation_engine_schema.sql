-- =========================================================================
-- RailConnect Simulation Platform - Flyway V2 Generation Engine Schema
-- =========================================================================

-- 1. Generation Runs (Audit and history of generation runs)
CREATE TABLE IF NOT EXISTS generation_runs (
    id UUID PRIMARY KEY,
    simulation_id UUID NOT NULL REFERENCES simulations(id) ON DELETE CASCADE,
    mode VARCHAR(20) NOT NULL DEFAULT 'ON',
    seed BIGINT NOT NULL DEFAULT 42,
    status VARCHAR(30) NOT NULL DEFAULT 'STARTED',
    start_time TIMESTAMPTZ NOT NULL,
    end_time TIMESTAMPTZ,
    generated_count INT NOT NULL DEFAULT 0,
    skipped_count INT NOT NULL DEFAULT 0,
    rejected_count INT NOT NULL DEFAULT 0,
    failed_count INT NOT NULL DEFAULT 0,
    summary_message VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_generation_runs_sim ON generation_runs(simulation_id);
CREATE INDEX IF NOT EXISTS idx_generation_runs_status ON generation_runs(status);

-- 2. Schedule Stops (Detailed timetable stops for each simulated train operation)
CREATE TABLE IF NOT EXISTS schedule_stops (
    id UUID PRIMARY KEY,
    train_operation_id UUID NOT NULL REFERENCES train_operations(id) ON DELETE CASCADE,
    station_id UUID NOT NULL REFERENCES stations(id),
    platform_id UUID REFERENCES platforms(id),
    stop_sequence INT NOT NULL,
    scheduled_arrival TIMESTAMPTZ,
    scheduled_departure TIMESTAMPTZ,
    dwell_duration_seconds INT NOT NULL DEFAULT 0,
    is_source BOOLEAN NOT NULL DEFAULT FALSE,
    is_destination BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT uk_operation_stop_sequence UNIQUE (train_operation_id, stop_sequence)
);

CREATE INDEX IF NOT EXISTS idx_schedule_stops_operation ON schedule_stops(train_operation_id);
CREATE INDEX IF NOT EXISTS idx_schedule_stops_station ON schedule_stops(station_id);
