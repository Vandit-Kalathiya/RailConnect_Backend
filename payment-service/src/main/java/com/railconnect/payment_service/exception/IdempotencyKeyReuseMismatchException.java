package com.railconnect.payment_service.exception;

import com.railconnect.common.exception.BaseException;

/**
 * Thrown when the same idempotency key is submitted with a DIFFERENT payload hash.
 * This is a conflict — not a retry — and must never be silently processed as either version.
 */
public class IdempotencyKeyReuseMismatchException extends BaseException {
    public IdempotencyKeyReuseMismatchException(String key) {
        super("IDEMPOTENCY_KEY_REUSE_MISMATCH",
            "The idempotency key has already been used with a different request payload: " + key +
            ". Use a new key for a different operation.");
    }
}
