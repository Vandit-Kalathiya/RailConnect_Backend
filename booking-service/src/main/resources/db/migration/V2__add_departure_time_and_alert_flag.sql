-- Flyway migration V2: Add departure_time and departure_alert_sent to bookings
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS departure_time VARCHAR(20);
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS departure_alert_sent BOOLEAN DEFAULT FALSE;
CREATE INDEX IF NOT EXISTS idx_bookings_departure_alert ON bookings(travel_date, departure_alert_sent);
