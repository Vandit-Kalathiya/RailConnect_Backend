package com.railconnect.payment_service.exception;

import com.railconnect.common.exception.BaseException;

/**
 * Thrown when a network timeout occurs during a provider call and the outcome
 * is genuinely unknown — the provider may or may not have processed the request.
 *
 * CRITICAL: This is NOT a failure. It must trigger status recovery via
 * getTransactionStatus() before any retry is permitted.
 */
public class ProviderOutcomeUnknownException extends BaseException {
    public ProviderOutcomeUnknownException(String provider, String operation, Throwable cause) {
        super("PROVIDER_OUTCOME_UNKNOWN",
            String.format(
                "Outcome of %s operation with provider %s is unknown due to network timeout. " +
                "Status recovery required before retry.", operation, provider),
            cause);
    }
}
