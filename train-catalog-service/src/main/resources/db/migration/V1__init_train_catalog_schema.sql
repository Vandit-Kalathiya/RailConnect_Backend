-- Initial Flyway schema for Train Catalog Service

CREATE TABLE IF NOT EXISTS stations (
    id VARCHAR(36) PRIMARY KEY,
    code VARCHAR(10) NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    city VARCHAR(100) NOT NULL,
    state VARCHAR(100) NOT NULL,
    zone VARCHAR(50),
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_stations_code ON stations(code);
CREATE INDEX IF NOT EXISTS idx_stations_city ON stations(city);

CREATE TABLE IF NOT EXISTS trains (
    id VARCHAR(36) PRIMARY KEY,
    train_number VARCHAR(10) NOT NULL UNIQUE,
    train_name VARCHAR(255) NOT NULL,
    train_type VARCHAR(50) NOT NULL,
    source_station_code VARCHAR(10) NOT NULL,
    destination_station_code VARCHAR(10) NOT NULL,
    runs_on_days VARCHAR(50) NOT NULL,
    active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_trains_number ON trains(train_number);
CREATE INDEX IF NOT EXISTS idx_trains_src_dest ON trains(source_station_code, destination_station_code);

CREATE TABLE IF NOT EXISTS schedules (
    id VARCHAR(36) PRIMARY KEY,
    train_id VARCHAR(36) NOT NULL REFERENCES trains(id) ON DELETE CASCADE,
    station_code VARCHAR(10) NOT NULL,
    stop_number INT NOT NULL,
    arrival_time VARCHAR(10),
    departure_time VARCHAR(10),
    distance_km INT NOT NULL,
    day_number INT DEFAULT 1
);

CREATE INDEX IF NOT EXISTS idx_schedules_train_id ON schedules(train_id);
CREATE INDEX IF NOT EXISTS idx_schedules_station_code ON schedules(station_code);

CREATE TABLE IF NOT EXISTS coaches (
    id VARCHAR(36) PRIMARY KEY,
    train_id VARCHAR(36) NOT NULL REFERENCES trains(id) ON DELETE CASCADE,
    coach_number VARCHAR(10) NOT NULL,
    travel_class VARCHAR(20) NOT NULL,
    total_seats INT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_coaches_train_id ON coaches(train_id);

CREATE TABLE IF NOT EXISTS inventories (
    id VARCHAR(36) PRIMARY KEY,
    train_id VARCHAR(36) NOT NULL REFERENCES trains(id) ON DELETE CASCADE,
    travel_date DATE NOT NULL,
    travel_class VARCHAR(20) NOT NULL,
    total_seats INT NOT NULL,
    available_seats INT NOT NULL,
    rac_seats INT NOT NULL,
    rac_available INT NOT NULL,
    waitlist_seats INT NOT NULL,
    waitlist_available INT NOT NULL,
    version BIGINT DEFAULT 0,
    CONSTRAINT uq_train_date_class UNIQUE(train_id, travel_date, travel_class)
);

CREATE INDEX IF NOT EXISTS idx_inventories_search ON inventories(train_id, travel_date, travel_class);

CREATE TABLE IF NOT EXISTS seat_holds (
    id VARCHAR(36) PRIMARY KEY,
    hold_reference VARCHAR(50) NOT NULL UNIQUE,
    train_id VARCHAR(36) NOT NULL,
    travel_date DATE NOT NULL,
    travel_class VARCHAR(20) NOT NULL,
    seat_numbers TEXT NOT NULL,
    held_seats_count INT NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    status VARCHAR(30) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_seat_holds_reference ON seat_holds(hold_reference);
CREATE INDEX IF NOT EXISTS idx_seat_holds_user ON seat_holds(user_id);

CREATE TABLE IF NOT EXISTS waitlist_entries (
    id VARCHAR(36) PRIMARY KEY,
    pnr VARCHAR(20) NOT NULL,
    train_id VARCHAR(36) NOT NULL,
    travel_date DATE NOT NULL,
    travel_class VARCHAR(20) NOT NULL,
    passenger_id VARCHAR(36) NOT NULL,
    passenger_name VARCHAR(255) NOT NULL,
    entry_type VARCHAR(20) NOT NULL,
    position INT NOT NULL,
    status VARCHAR(30) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_waitlist_pnr ON waitlist_entries(pnr);
CREATE INDEX IF NOT EXISTS idx_waitlist_train_date ON waitlist_entries(train_id, travel_date, travel_class, entry_type, position);
