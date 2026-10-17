package com.railconnect.payment_service.exception;

import com.railconnect.common.exception.BaseException;

public class PaymentNotFoundException extends BaseException {
    public PaymentNotFoundException(String transactionId) {
        super("PAYMENT_NOT_FOUND", "Payment transaction not found: " + transactionId);
    }
}
