package com.railconnect.train_catalog_service.allocation.exception;

import com.railconnect.common.exception.SeatUnavailableException;

/**
 * Raised when a seat claim loses a race to a concurrent booking.
 *
 * <p>Extends the platform's {@link SeatUnavailableException} so it is reported as HTTP 409 with the
 * {@code SEAT_UNAVAILABLE} code, which is exactly the "could not book your seat, it's full"
 * outcome: the customer who commits first gets the berth, and the other one is told the seat is
 * gone rather than being silently confirmed without one.
 */
public class SeatClaimConflictException extends SeatUnavailableException {

    public SeatClaimConflictException(String message) {
        super(message);
    }

    public SeatClaimConflictException(String message, Throwable cause) {
        super(message);
        initCause(cause);
    }
}
