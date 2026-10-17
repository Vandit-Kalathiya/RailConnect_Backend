package com.railconnect.payment_service.domain;

/**
 * Canonical payment method types used across the entire platform.
 * Provider-specific method names are normalized to these by each adapter.
 * The frontend queries provider capabilities to determine which to display.
 */
public enum PaymentMethodType {
    CARD,
    UPI,
    NET_BANKING,
    NETBANKING,
    WALLET,
    OTHER
}
