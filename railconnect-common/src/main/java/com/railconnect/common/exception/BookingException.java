package com.railconnect.common.exception;

public class BookingException extends BaseException {
    public BookingException(String message) {
        super("BOOKING_ERROR", message);
    }

    public BookingException(String code, String message) {
        super(code, message);
    }
}
