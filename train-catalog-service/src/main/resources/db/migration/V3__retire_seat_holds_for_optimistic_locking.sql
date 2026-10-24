-- =============================================================================
-- V3: Retire seat holds in favour of optimistic-locking seat claims
-- =============================================================================
-- Seats are no longer held for a passenger who is still deciding. A berth is claimed with a
-- compare-and-set on seat_segment_occupancies.version, so the passenger who commits and pays
-- first keeps it and anyone who loses the race is told the seat is gone.
--
-- That removes the reason for these three hold-era artefacts:
--
--   1. seat_allocations.expires_at was NOT NULL, so every allocation had to carry a deadline.
--      Nothing expires any more, so the column becomes nullable and is left unset.
--   2. seat_allocations.hold_reference was UNIQUE and always populated. It is now unused, and
--      the UNIQUE index has to go because multiple rows would all hold NULL.
--   3. seat_holds drove the separate counter-based hold path. The table is kept (history and
--      the booking-service Kafka contract still reference the concept) but any hold that was
--      still open when this migration runs is closed out, so no stale row keeps claiming seats.
--
-- V1 and V2 are applied and immutable; this migration only relaxes constraints.
-- =============================================================================

-- 1. Allocations no longer carry an expiry.
ALTER TABLE seat_allocations
    ALTER COLUMN expires_at DROP NOT NULL;

-- 2. Release the uniqueness on hold_reference so allocations can legitimately have none.
DROP INDEX IF EXISTS idx_allocations_hold_ref;

ALTER TABLE seat_allocations
    DROP CONSTRAINT IF EXISTS seat_allocations_hold_reference_key;

-- 3. Close out any hold that was still open, so no orphaned hold row keeps seats reserved.
UPDATE seat_holds
   SET status = 'RELEASED'
 WHERE status = 'HELD';

-- Supporting index for the claim path: the compare-and-set filters on id + version, and the
-- availability reads scan by train operation and travel date.
CREATE INDEX IF NOT EXISTS idx_seat_seg_op_version
    ON seat_segment_occupancies(train_operation_id, version);

CREATE INDEX IF NOT EXISTS idx_allocations_status
    ON seat_allocations(status);
