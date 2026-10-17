package com.railconnect.payment_service.exception;

import com.railconnect.common.exception.BaseException;

/** Thrown when a provider's circuit breaker is open or provider is known to be unavailable. */
public class ProviderUnavailableException extends BaseException {
    public ProviderUnavailableException(String provider) {
        super("PROVIDER_UNAVAILABLE",
            "Payment provider is temporarily unavailable: " + provider + ". Please retry later.");
    }

    public ProviderUnavailableException(String provider, String message) {
        super("PROVIDER_UNAVAILABLE", "[" + provider + "] " + message);
    }

    public ProviderUnavailableException(String provider, Throwable cause) {
        super("PROVIDER_UNAVAILABLE",
            "Payment provider is temporarily unavailable: " + provider, cause);
    }
}
