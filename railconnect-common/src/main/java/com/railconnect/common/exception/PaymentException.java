package com.railconnect.common.exception;

public class PaymentException extends BaseException {
    public PaymentException(String message) {
        super("PAYMENT_ERROR", message);
    }

    public PaymentException(String code, String message) {
        super(code, message);
    }
}
