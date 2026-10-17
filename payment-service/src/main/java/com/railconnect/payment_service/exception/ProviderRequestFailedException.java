package com.railconnect.payment_service.exception;

import com.railconnect.common.exception.BaseException;

/** Thrown when a provider definitively rejects a request (not a timeout or transient error). */
public class ProviderRequestFailedException extends BaseException {
    public ProviderRequestFailedException(String provider, String providerMessage) {
        super("PROVIDER_REQUEST_FAILED",
            String.format("Provider %s rejected request: %s", provider, providerMessage));
    }

    public ProviderRequestFailedException(String provider, String operation, String providerMessage) {
        super("PROVIDER_REQUEST_FAILED",
            String.format("Provider %s rejected %s: %s", provider, operation, providerMessage));
    }

    public ProviderRequestFailedException(String provider, String operation, String providerMessage, Throwable cause) {
        super("PROVIDER_REQUEST_FAILED",
            String.format("Provider %s rejected %s: %s", provider, operation, providerMessage), cause);
    }
}
