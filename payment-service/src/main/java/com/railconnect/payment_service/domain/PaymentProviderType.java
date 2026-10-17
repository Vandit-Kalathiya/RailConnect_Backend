package com.railconnect.payment_service.domain;

/**
 * Supported payment providers. Used as stable registry keys.
 * Adding a new provider: implement PaymentProvider, register with this type.
 */
public enum PaymentProviderType {
    RAZORPAY("razorpay"),
    CASHFREE("cashfree");

    private final String key;

    PaymentProviderType(String key) {
        this.key = key;
    }

    public String getKey() {
        return key;
    }

    public static PaymentProviderType fromKey(String key) {
        for (PaymentProviderType type : values()) {
            if (type.key.equalsIgnoreCase(key) || type.name().equalsIgnoreCase(key)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown payment provider: " + key);
    }

    public static PaymentProviderType fromCode(String code) {
        return fromKey(code);
    }
}
