-- =========================================================================
-- RailConnect Simulation Platform - Flyway V5 Decouple Catalog Tables
-- Remove duplicate master data tables managed by train-catalog-service
-- =========================================================================

-- 1. Remove Foreign Key Constraints linking to catalog tables
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.table_constraints WHERE constraint_name = 'train_operations_train_id_fkey') THEN
        ALTER TABLE train_operations DROP CONSTRAINT train_operations_train_id_fkey;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.table_constraints WHERE constraint_name = 'train_operations_current_station_id_fkey') THEN
        ALTER TABLE train_operations DROP CONSTRAINT train_operations_current_station_id_fkey;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.table_constraints WHERE constraint_name = 'train_operations_current_track_section_id_fkey') THEN
        ALTER TABLE train_operations DROP CONSTRAINT train_operations_current_track_section_id_fkey;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.table_constraints WHERE constraint_name = 'train_operations_current_platform_id_fkey') THEN
        ALTER TABLE train_operations DROP CONSTRAINT train_operations_current_platform_id_fkey;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.table_constraints WHERE constraint_name = 'schedule_stops_station_id_fkey') THEN
        ALTER TABLE schedule_stops DROP CONSTRAINT schedule_stops_station_id_fkey;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.table_constraints WHERE constraint_name = 'schedule_stops_platform_id_fkey') THEN
        ALTER TABLE schedule_stops DROP CONSTRAINT schedule_stops_platform_id_fkey;
    END IF;
END $$;

-- 2. Modify train_operations to store catalog metadata directly
ALTER TABLE IF EXISTS train_operations 
    ALTER COLUMN train_id TYPE VARCHAR(50),
    ADD COLUMN IF NOT EXISTS train_name VARCHAR(150),
    ADD COLUMN IF NOT EXISTS train_type VARCHAR(50),
    ADD COLUMN IF NOT EXISTS source_station_code VARCHAR(10),
    ADD COLUMN IF NOT EXISTS destination_station_code VARCHAR(10),
    ADD COLUMN IF NOT EXISTS current_station_code VARCHAR(10),
    ADD COLUMN IF NOT EXISTS current_platform_number VARCHAR(10);

-- 3. Modify schedule_stops to store station code and sequence metadata
ALTER TABLE IF EXISTS schedule_stops
    ALTER COLUMN station_id DROP NOT NULL,
    ADD COLUMN IF NOT EXISTS station_code VARCHAR(10),
    ADD COLUMN IF NOT EXISTS station_name VARCHAR(150),
    ADD COLUMN IF NOT EXISTS platform_number VARCHAR(10),
    ADD COLUMN IF NOT EXISTS distance_km INT DEFAULT 0,
    ADD COLUMN IF NOT EXISTS day_number INT DEFAULT 1;

CREATE INDEX IF NOT EXISTS idx_schedule_stops_station_code ON schedule_stops(station_code);
CREATE INDEX IF NOT EXISTS idx_train_operations_current_station_code ON train_operations(current_station_code);

-- 4. Drop duplicate master catalog tables
DROP TABLE IF EXISTS seats CASCADE;
DROP TABLE IF EXISTS coaches CASCADE;
DROP TABLE IF EXISTS track_sections CASCADE;
DROP TABLE IF EXISTS junctions CASCADE;
DROP TABLE IF EXISTS platforms CASCADE;
DROP TABLE IF EXISTS trains CASCADE;
DROP TABLE IF EXISTS train_templates CASCADE;
DROP TABLE IF EXISTS stations CASCADE;
