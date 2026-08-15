package com.railconnect.common.exception;

public class HoldExpiredException extends BaseException {
    public HoldExpiredException(String message) {
        super("HOLD_EXPIRED", message);
    }
}
