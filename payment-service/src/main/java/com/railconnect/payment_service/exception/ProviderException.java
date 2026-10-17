package com.railconnect.payment_service.exception;

import com.railconnect.common.exception.BaseException;

/**
 * Base exception for errors occurring during payment provider communication.
 */
public class ProviderException extends BaseException {

    private final String provider;
    private final String rawErrorCode;

    public ProviderException(String provider, String message) {
        super("PROVIDER_ERROR", "[" + provider + "] " + message);
        this.provider = provider;
        this.rawErrorCode = null;
    }

    public ProviderException(String provider, String message, Throwable cause) {
        super("PROVIDER_ERROR", "[" + provider + "] " + message, cause);
        this.provider = provider;
        this.rawErrorCode = null;
    }

    public ProviderException(String provider, String rawErrorCode, String message, Throwable cause) {
        super("PROVIDER_ERROR", "[" + provider + "] (" + rawErrorCode + ") " + message, cause);
        this.provider = provider;
        this.rawErrorCode = rawErrorCode;
    }

    public String getProvider() {
        return provider;
    }

    public String getRawErrorCode() {
        return rawErrorCode;
    }
}
