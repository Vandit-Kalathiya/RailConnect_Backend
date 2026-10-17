package com.railconnect.payment_service.exception;

import com.railconnect.common.exception.BaseException;

public class RefundNotFoundException extends BaseException {
    public RefundNotFoundException(String refundId) {
        super("REFUND_NOT_FOUND", "Refund not found: " + refundId);
    }
}
