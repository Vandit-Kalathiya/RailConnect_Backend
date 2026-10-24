package com.railconnect.payment_service.exception;

import com.railconnect.common.exception.BaseException;

/**
 * Thrown when a payment provider is selected but its credentials or flow settings are missing or
 * still placeholders.
 *
 * <p>This exists so an unconfigured gateway fails closed: it can never create an order, and it can
 * never be used to treat an unverifiable payment as successful.
 */
public class ProviderConfigurationException extends BaseException {
    public ProviderConfigurationException(String provider, String message) {
        super("PROVIDER_NOT_CONFIGURED", "[" + provider + "] " + message);
    }

    public ProviderConfigurationException(String provider, String message, Throwable cause) {
        super("PROVIDER_NOT_CONFIGURED", "[" + provider + "] " + message, cause);
    }
}
