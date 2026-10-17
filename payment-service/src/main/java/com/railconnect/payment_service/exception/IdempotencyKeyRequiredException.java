package com.railconnect.payment_service.exception;

import com.railconnect.common.exception.BaseException;

public class IdempotencyKeyRequiredException extends BaseException {
    public IdempotencyKeyRequiredException(String operation) {
        super("IDEMPOTENCY_KEY_REQUIRED",
            "Idempotency-Key header is required for operation: " + operation);
    }
}
