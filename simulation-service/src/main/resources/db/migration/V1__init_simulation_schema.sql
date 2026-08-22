-- =========================================================================
-- RailConnect Simulation Platform - Flyway V1 Initial Schema
-- =========================================================================

-- 1. Stations
CREATE TABLE IF NOT EXISTS stations (
    id UUID PRIMARY KEY,
    code VARCHAR(10) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    city VARCHAR(100),
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    platform_count INT NOT NULL DEFAULT 1,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX IF NOT EXISTS idx_stations_code ON stations(code);
CREATE INDEX IF NOT EXISTS idx_stations_active ON stations(active);

-- 2. Platforms
CREATE TABLE IF NOT EXISTS platforms (
    id UUID PRIMARY KEY,
    station_id UUID NOT NULL REFERENCES stations(id) ON DELETE CASCADE,
    platform_number VARCHAR(10) NOT NULL,
    length_meters DOUBLE PRECISION DEFAULT 600.0,
    is_electrified BOOLEAN NOT NULL DEFAULT TRUE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_station_platform UNIQUE (station_id, platform_number)
);

CREATE INDEX IF NOT EXISTS idx_platforms_station ON platforms(station_id);

-- 3. Junctions
CREATE TABLE IF NOT EXISTS junctions (
    id UUID PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    station_id UUID REFERENCES stations(id) ON DELETE SET NULL,
    max_concurrent_trains INT NOT NULL DEFAULT 1,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX IF NOT EXISTS idx_junctions_station ON junctions(station_id);

-- 4. Track Sections
CREATE TABLE IF NOT EXISTS track_sections (
    id UUID PRIMARY KEY,
    from_station_id UUID NOT NULL REFERENCES stations(id) ON DELETE RESTRICT,
    to_station_id UUID NOT NULL REFERENCES stations(id) ON DELETE RESTRICT,
    distance_km DOUBLE PRECISION NOT NULL,
    min_headway_seconds INT NOT NULL DEFAULT 120,
    max_speed_kmh DOUBLE PRECISION NOT NULL DEFAULT 130.0,
    track_type VARCHAR(30) NOT NULL DEFAULT 'ELECTRIFIED_DOUBLE',
    direction VARCHAR(20) NOT NULL DEFAULT 'BIDIRECTIONAL',
    capacity INT NOT NULL DEFAULT 1,
    is_electrified BOOLEAN NOT NULL DEFAULT TRUE,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX IF NOT EXISTS idx_track_sections_from ON track_sections(from_station_id);
CREATE INDEX IF NOT EXISTS idx_track_sections_to ON track_sections(to_station_id);
CREATE INDEX IF NOT EXISTS idx_track_sections_active ON track_sections(active);

-- 5. Train Templates
CREATE TABLE IF NOT EXISTS train_templates (
    id UUID PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    coach_composition_rule VARCHAR(255),
    avg_speed_kmh DOUBLE PRECISION NOT NULL DEFAULT 80.0,
    max_speed_kmh DOUBLE PRECISION NOT NULL DEFAULT 130.0,
    typical_halt_duration_seconds INT NOT NULL DEFAULT 180,
    default_priority INT NOT NULL DEFAULT 3,
    operating_pattern VARCHAR(100) DEFAULT 'DAILY'
);

-- 6. Trains (Master)
CREATE TABLE IF NOT EXISTS trains (
    id UUID PRIMARY KEY,
    train_number VARCHAR(20) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    type VARCHAR(30) NOT NULL,
    template_id UUID REFERENCES train_templates(id) ON DELETE SET NULL,
    source_station_id UUID NOT NULL REFERENCES stations(id),
    destination_station_id UUID NOT NULL REFERENCES stations(id),
    route_id UUID,
    running_days VARCHAR(50) DEFAULT 'MON,TUE,WED,THU,FRI,SAT,SUN',
    priority INT NOT NULL DEFAULT 3,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX IF NOT EXISTS idx_trains_number ON trains(train_number);
CREATE INDEX IF NOT EXISTS idx_trains_type ON trains(type);
CREATE INDEX IF NOT EXISTS idx_trains_source_dest ON trains(source_station_id, destination_station_id);

-- 7. Simulations
CREATE TABLE IF NOT EXISTS simulations (
    id UUID PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'CREATED',
    clock_mode VARCHAR(30) NOT NULL DEFAULT 'REAL_TIME',
    speed_factor DOUBLE PRECISION NOT NULL DEFAULT 1.0,
    seed BIGINT NOT NULL DEFAULT 42,
    simulation_time TIMESTAMPTZ,
    simulation_anchor TIMESTAMPTZ,
    wall_clock_anchor TIMESTAMPTZ,
    start_time TIMESTAMPTZ,
    end_time TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_simulations_status ON simulations(status);

-- 8. Train Operations (Simulated Journeys)
CREATE TABLE IF NOT EXISTS train_operations (
    id UUID PRIMARY KEY,
    train_id UUID NOT NULL REFERENCES trains(id),
    train_number VARCHAR(20) NOT NULL,
    journey_date DATE NOT NULL,
    simulation_id UUID NOT NULL REFERENCES simulations(id) ON DELETE CASCADE,
    state VARCHAR(30) NOT NULL DEFAULT 'SCHEDULED',
    current_priority INT NOT NULL DEFAULT 3,
    scheduled_departure_time TIMESTAMPTZ,
    scheduled_arrival_time TIMESTAMPTZ,
    actual_departure_time TIMESTAMPTZ,
    actual_arrival_time TIMESTAMPTZ,
    current_station_id UUID REFERENCES stations(id),
    current_track_section_id UUID REFERENCES track_sections(id),
    current_platform_id UUID REFERENCES platforms(id),
    delay_minutes INT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_train_journey_simulation UNIQUE (train_id, journey_date, simulation_id)
);

CREATE INDEX IF NOT EXISTS idx_train_operations_sim_state ON train_operations(simulation_id, state);
CREATE INDEX IF NOT EXISTS idx_train_operations_train_date ON train_operations(train_id, journey_date);
CREATE INDEX IF NOT EXISTS idx_train_operations_current_station ON train_operations(current_station_id);
CREATE INDEX IF NOT EXISTS idx_train_operations_current_track ON train_operations(current_track_section_id);

-- 9. Coaches
CREATE TABLE IF NOT EXISTS coaches (
    id UUID PRIMARY KEY,
    train_operation_id UUID NOT NULL REFERENCES train_operations(id) ON DELETE CASCADE,
    coach_number VARCHAR(20) NOT NULL,
    type VARCHAR(30) NOT NULL,
    sequence_number INT NOT NULL,
    capacity INT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_coaches_operation ON coaches(train_operation_id);

-- 10. Seats
CREATE TABLE IF NOT EXISTS seats (
    id UUID PRIMARY KEY,
    coach_id UUID NOT NULL REFERENCES coaches(id) ON DELETE CASCADE,
    seat_number VARCHAR(10) NOT NULL,
    berth_type VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE'
);

CREATE INDEX IF NOT EXISTS idx_seats_coach ON seats(coach_id);
