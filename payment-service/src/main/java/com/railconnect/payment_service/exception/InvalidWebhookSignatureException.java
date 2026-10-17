package com.railconnect.payment_service.exception;

import com.railconnect.common.exception.BaseException;

public class InvalidWebhookSignatureException extends BaseException {
    public InvalidWebhookSignatureException(String provider) {
        super("INVALID_WEBHOOK_SIGNATURE",
            "Webhook signature verification failed for provider: " + provider +
            ". Payload rejected — no state changes applied.");
    }
}
