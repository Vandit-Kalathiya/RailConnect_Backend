package com.railconnect.payment_service.exception;

import com.railconnect.common.exception.BaseException;
import com.railconnect.payment_service.domain.PaymentStatus;

public class PaymentInvalidStateException extends BaseException {
    public PaymentInvalidStateException(String transactionId, PaymentStatus current, String operation) {
        super("PAYMENT_INVALID_STATE",
            String.format("Payment %s is in state %s which does not permit operation: %s",
                transactionId, current, operation));
    }
}
