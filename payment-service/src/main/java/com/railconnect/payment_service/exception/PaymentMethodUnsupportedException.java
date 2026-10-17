package com.railconnect.payment_service.exception;

import com.railconnect.common.exception.BaseException;
import com.railconnect.payment_service.domain.PaymentMethodType;

public class PaymentMethodUnsupportedException extends BaseException {
    public PaymentMethodUnsupportedException(PaymentMethodType method, String provider) {
        super("PAYMENT_METHOD_UNSUPPORTED",
            String.format("Payment method %s is not supported by provider %s", method, provider));
    }
}
