package com.railconnect.common.exception;

public class SeatUnavailableException extends BaseException {
    public SeatUnavailableException(String message) {
        super("SEAT_UNAVAILABLE", message);
    }
}
