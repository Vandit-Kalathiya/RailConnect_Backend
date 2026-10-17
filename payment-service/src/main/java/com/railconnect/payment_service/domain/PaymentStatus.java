package com.railconnect.payment_service.domain;

/**
 * Canonical payment statuses for the RailConnect payment lifecycle.
 * The state machine in PaymentStateMachine governs all valid transitions.
 * Terminal states: FAILED, EXPIRED, REFUNDED, DISPUTED (require manual resolution).
 */
public enum PaymentStatus {
    INITIATED,
    PENDING,
    AUTHORIZED,
    CAPTURED,
    PARTIALLY_REFUNDED,
    REFUNDED,
    FAILED,
    EXPIRED,
    DISPUTED;

    public boolean isTerminal() {
        return this == FAILED || this == EXPIRED || this == REFUNDED || this == DISPUTED;
    }

    public boolean isRefundEligible() {
        return this == CAPTURED || this == PARTIALLY_REFUNDED;
    }

    public boolean canRefund() {
        return isRefundEligible();
    }

    public boolean isPending() {
        return this == INITIATED || this == PENDING || this == AUTHORIZED;
    }

    public static java.util.List<PaymentStatus> terminalStatuses() {
        return java.util.List.of(FAILED, EXPIRED, REFUNDED, DISPUTED);
    }
}
