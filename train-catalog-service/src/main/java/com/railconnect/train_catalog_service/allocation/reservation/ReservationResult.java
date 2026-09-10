package com.railconnect.train_catalog_service.allocation.reservation;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

public record ReservationResult(
    boolean isSuccess,
    String status, // "SUCCESS", "CONFLICT", "STALE_SNAPSHOT", "INFEASIBLE"
    String holdReference,
    Instant expiresAt,
    List<String> reservedSeats,
    String failureReason
) {
    public static ReservationResult success(String holdRef, Instant expiresAt, List<String> seats) {
        return new ReservationResult(true, "SUCCESS", holdRef, expiresAt, seats, null);
    }

    public static ReservationResult conflict(String failureReason) {
        return new ReservationResult(false, "CONFLICT", null, null, Collections.emptyList(), failureReason);
    }

    public static ReservationResult staleSnapshot(String failureReason) {
        return new ReservationResult(false, "STALE_SNAPSHOT", null, null, Collections.emptyList(), failureReason);
    }

    public static ReservationResult infeasible(String failureReason) {
        return new ReservationResult(false, "INFEASIBLE", null, null, Collections.emptyList(), failureReason);
    }
}
