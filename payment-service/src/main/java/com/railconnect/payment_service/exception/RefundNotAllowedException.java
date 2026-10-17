package com.railconnect.payment_service.exception;

import com.railconnect.common.exception.BaseException;
import com.railconnect.payment_service.domain.PaymentStatus;

public class RefundNotAllowedException extends BaseException {
    public RefundNotAllowedException(String transactionId, PaymentStatus currentStatus) {
        super("REFUND_NOT_ALLOWED",
            String.format("Refund is not allowed for transaction %s in status %s. " +
                "Transaction must be CAPTURED or PARTIALLY_REFUNDED.", transactionId, currentStatus));
    }
}
