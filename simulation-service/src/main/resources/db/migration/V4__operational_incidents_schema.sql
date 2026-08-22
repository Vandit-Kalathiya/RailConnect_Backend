-- =========================================================================
-- RailConnect Simulation Platform - Flyway V4 Operational Incidents Schema
-- =========================================================================

CREATE TABLE IF NOT EXISTS operational_incidents (
    id UUID PRIMARY KEY,
    simulation_id UUID REFERENCES simulations(id) ON DELETE SET NULL,
    summary VARCHAR(500) NOT NULL,
    cause VARCHAR(50) NOT NULL,
    section_code VARCHAR(50),
    station_code VARCHAR(50),
    resolution_applied VARCHAR(100) NOT NULL,
    delay_recovered_minutes INT NOT NULL DEFAULT 0,
    effectiveness_score DOUBLE PRECISION NOT NULL DEFAULT 1.0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_incidents_cause ON operational_incidents(cause);
CREATE INDEX IF NOT EXISTS idx_incidents_sim ON operational_incidents(simulation_id);
