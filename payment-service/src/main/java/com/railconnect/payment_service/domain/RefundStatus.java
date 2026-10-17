package com.railconnect.payment_service.domain;

/**
 * Canonical refund sub-state machine statuses.
 * A Transaction moves to PARTIALLY_REFUNDED / REFUNDED ONLY when
 * the corresponding Refund reaches REFUND_COMPLETED.
 */
public enum RefundStatus {
    REFUND_REQUESTED,
    REFUND_PROCESSING,
    REFUND_COMPLETED,
    REFUND_FAILED;

    public boolean isTerminal() {
        return this == REFUND_COMPLETED || this == REFUND_FAILED;
    }
}
