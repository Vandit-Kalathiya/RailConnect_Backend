-- Initial Flyway schema for Booking Service

CREATE TABLE IF NOT EXISTS bookings (
    id VARCHAR(36) PRIMARY KEY,
    pnr VARCHAR(20) NOT NULL UNIQUE,
    user_id VARCHAR(36) NOT NULL,
    train_id VARCHAR(36) NOT NULL,
    train_number VARCHAR(10) NOT NULL,
    train_name VARCHAR(255) NOT NULL,
    origin_station_code VARCHAR(10) NOT NULL,
    destination_station_code VARCHAR(10) NOT NULL,
    travel_date DATE NOT NULL,
    travel_class VARCHAR(20) NOT NULL,
    quota VARCHAR(30) DEFAULT 'GENERAL',
    total_fare DECIMAL(10,2) NOT NULL,
    status VARCHAR(30) NOT NULL,
    hold_reference VARCHAR(50),
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_bookings_pnr ON bookings(pnr);
CREATE INDEX IF NOT EXISTS idx_bookings_user_id ON bookings(user_id);
CREATE INDEX IF NOT EXISTS idx_bookings_status ON bookings(status);
CREATE INDEX IF NOT EXISTS idx_bookings_travel_date ON bookings(travel_date);

CREATE TABLE IF NOT EXISTS booking_passengers (
    id VARCHAR(36) PRIMARY KEY,
    booking_id VARCHAR(36) NOT NULL REFERENCES bookings(id) ON DELETE CASCADE,
    full_name VARCHAR(255) NOT NULL,
    age INT NOT NULL,
    gender VARCHAR(20) NOT NULL,
    berth_preference VARCHAR(30),
    allocated_seat VARCHAR(20),
    status VARCHAR(30) NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_booking_passengers_booking ON booking_passengers(booking_id);

CREATE TABLE IF NOT EXISTS cancellations (
    id VARCHAR(36) PRIMARY KEY,
    booking_id VARCHAR(36) NOT NULL,
    pnr VARCHAR(20) NOT NULL,
    reason VARCHAR(255),
    refund_amount DECIMAL(10,2) NOT NULL,
    cancellation_fee DECIMAL(10,2) NOT NULL,
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_cancellations_pnr ON cancellations(pnr);

CREATE TABLE IF NOT EXISTS booking_audit_logs (
    id VARCHAR(36) PRIMARY KEY,
    booking_id VARCHAR(36) NOT NULL,
    action VARCHAR(50) NOT NULL,
    details TEXT,
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_audit_booking_id ON booking_audit_logs(booking_id);
