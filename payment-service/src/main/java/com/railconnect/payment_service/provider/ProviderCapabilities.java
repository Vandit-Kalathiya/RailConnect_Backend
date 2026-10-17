package com.railconnect.payment_service.provider;

import com.railconnect.payment_service.domain.PaymentMethodType;
import com.railconnect.payment_service.domain.PaymentProviderType;

import java.util.Collections;
import java.util.Set;

/**
 * Declares the capabilities supported by a payment provider adapter.
 */
public class ProviderCapabilities {

    private final PaymentProviderType providerType;
    private final Set<PaymentMethodType> supportedMethods;
    private final Set<String> supportedCurrencies;
    private final boolean supportsPartialRefund;
    private final boolean supportsInstantRefund;
    private final boolean supportsCapture;

    public ProviderCapabilities(PaymentProviderType providerType,
                                Set<PaymentMethodType> supportedMethods,
                                Set<String> supportedCurrencies,
                                boolean supportsPartialRefund,
                                boolean supportsInstantRefund,
                                boolean supportsCapture) {
        this.providerType = providerType;
        this.supportedMethods = Collections.unmodifiableSet(supportedMethods);
        this.supportedCurrencies = Collections.unmodifiableSet(supportedCurrencies);
        this.supportsPartialRefund = supportsPartialRefund;
        this.supportsInstantRefund = supportsInstantRefund;
        this.supportsCapture = supportsCapture;
    }

    public PaymentProviderType getProviderType() {
        return providerType;
    }

    public Set<PaymentMethodType> getSupportedMethods() {
        return supportedMethods;
    }

    public Set<String> getSupportedCurrencies() {
        return supportedCurrencies;
    }

    public boolean isSupportsPartialRefund() {
        return supportsPartialRefund;
    }

    public boolean isSupportsInstantRefund() {
        return supportsInstantRefund;
    }

    public boolean isSupportsCapture() {
        return supportsCapture;
    }

    public boolean supportsMethod(PaymentMethodType method) {
        return supportedMethods.contains(method);
    }

    public boolean supportsCurrency(String currency) {
        return supportedCurrencies.contains(currency != null ? currency.toUpperCase() : null);
    }
}
