-- Flyway Migration V2: Intelligent Seat Allocation Schema
-- Supporting Segment-Aware BitSets, Allocations, Assignments, and Audit Decisions

CREATE TABLE IF NOT EXISTS seat_segment_occupancies (
    id VARCHAR(36) PRIMARY KEY,
    train_id VARCHAR(36) NOT NULL,
    train_operation_id VARCHAR(100) NOT NULL,
    travel_date DATE NOT NULL,
    travel_class VARCHAR(20) NOT NULL,
    coach_id VARCHAR(36) NOT NULL,
    coach_number VARCHAR(10) NOT NULL,
    seat_number INT NOT NULL,
    berth_type VARCHAR(20) NOT NULL,
    seat_position VARCHAR(20) NOT NULL,
    is_accessible BOOLEAN DEFAULT FALSE,
    is_near_lavatory BOOLEAN DEFAULT FALSE,
    deck VARCHAR(10) DEFAULT 'SINGLE',
    occupied_segments_bitmap BYTEA NOT NULL,
    version BIGINT DEFAULT 0,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT uq_seat_op_coach_seat UNIQUE(train_operation_id, coach_number, seat_number)
);

CREATE INDEX IF NOT EXISTS idx_seat_seg_op_class ON seat_segment_occupancies(train_operation_id, travel_class);
CREATE INDEX IF NOT EXISTS idx_seat_seg_train_date ON seat_segment_occupancies(train_id, travel_date);

CREATE TABLE IF NOT EXISTS seat_allocations (
    id VARCHAR(36) PRIMARY KEY,
    request_id VARCHAR(50) NOT NULL,
    train_operation_id VARCHAR(100) NOT NULL,
    travel_date DATE NOT NULL,
    travel_class VARCHAR(20) NOT NULL,
    status VARCHAR(30) NOT NULL,
    quality VARCHAR(30) NOT NULL,
    idempotency_key VARCHAR(100) UNIQUE,
    snapshot_version BIGINT NOT NULL,
    strategy_used VARCHAR(50) NOT NULL,
    hold_reference VARCHAR(50) UNIQUE,
    expires_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_allocations_idempotency ON seat_allocations(idempotency_key);
CREATE INDEX IF NOT EXISTS idx_allocations_hold_ref ON seat_allocations(hold_reference);
CREATE INDEX IF NOT EXISTS idx_allocations_train_op ON seat_allocations(train_operation_id);

CREATE TABLE IF NOT EXISTS seat_allocation_assignments (
    id VARCHAR(36) PRIMARY KEY,
    allocation_id VARCHAR(36) NOT NULL REFERENCES seat_allocations(id) ON DELETE CASCADE,
    passenger_id VARCHAR(50) NOT NULL,
    seat_id VARCHAR(50),
    coach_number VARCHAR(10),
    seat_number INT,
    berth_type VARCHAR(20),
    from_segment_index INT NOT NULL,
    to_segment_index_exclusive INT NOT NULL,
    status VARCHAR(20) NOT NULL,
    queue_position INT DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_assignments_allocation ON seat_allocation_assignments(allocation_id);
CREATE INDEX IF NOT EXISTS idx_assignments_passenger ON seat_allocation_assignments(passenger_id);

CREATE TABLE IF NOT EXISTS seat_allocation_decisions (
    id VARCHAR(36) PRIMARY KEY,
    allocation_id VARCHAR(36) NOT NULL REFERENCES seat_allocations(id) ON DELETE CASCADE,
    passenger_id VARCHAR(50) NOT NULL,
    chosen_seat_id VARCHAR(50),
    total_score DOUBLE PRECISION NOT NULL,
    score_breakdown TEXT,
    reasons TEXT,
    trade_offs TEXT,
    strategy_used VARCHAR(50) NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_decisions_allocation ON seat_allocation_decisions(allocation_id);
