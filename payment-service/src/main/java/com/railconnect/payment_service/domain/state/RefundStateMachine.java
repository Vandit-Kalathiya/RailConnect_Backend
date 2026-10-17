package com.railconnect.payment_service.domain.state;

import com.railconnect.payment_service.domain.RefundStatus;
import com.railconnect.payment_service.exception.InvalidStateTransitionException;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Pure, stateless refund sub-state machine.
 *
 * Governs all valid PaymentRefund state transitions.
 * A Transaction ONLY moves to PARTIALLY_REFUNDED/REFUNDED after a
 * corresponding Refund reaches REFUND_COMPLETED — never on REFUND_REQUESTED alone.
 */
public final class RefundStateMachine {

    private RefundStateMachine() {}

    private static final Map<RefundStatus, Set<RefundStatus>> ALLOWED_TRANSITIONS =
        Map.ofEntries(
            Map.entry(RefundStatus.REFUND_REQUESTED,
                EnumSet.of(
                    RefundStatus.REFUND_PROCESSING,
                    RefundStatus.REFUND_COMPLETED,
                    RefundStatus.REFUND_FAILED)),

            Map.entry(RefundStatus.REFUND_PROCESSING,
                EnumSet.of(
                    RefundStatus.REFUND_COMPLETED,
                    RefundStatus.REFUND_FAILED)),

            // Terminal states
            Map.entry(RefundStatus.REFUND_COMPLETED, Collections.emptySet()),
            Map.entry(RefundStatus.REFUND_FAILED,    Collections.emptySet())
        );

    /**
     * Validates and returns the target status if the transition is permitted.
     *
     * @param current   current status of the refund
     * @param target    desired target status
     * @param context   human-readable context for anomaly logging
     * @return target status if valid
     * @throws InvalidStateTransitionException if not permitted
     */
    public static RefundStatus transition(RefundStatus current, RefundStatus target) {
        return transition(current, target, "DEFAULT");
    }

    public static RefundStatus transition(RefundStatus current,
                                          RefundStatus target,
                                          String context) {
        Set<RefundStatus> allowed = ALLOWED_TRANSITIONS.getOrDefault(current, Collections.emptySet());
        if (!allowed.contains(target)) {
            throw new InvalidStateTransitionException(
                "REFUND_INVALID_TRANSITION",
                String.format(
                    "Cannot transition PaymentRefund from %s to %s [context=%s]",
                    current, target, context)
            );
        }
        return target;
    }

    public static boolean isValidTransition(RefundStatus current, RefundStatus target) {
        return ALLOWED_TRANSITIONS.getOrDefault(current, Collections.emptySet()).contains(target);
    }

    public static boolean canTransition(RefundStatus current, RefundStatus target) {
        return isValidTransition(current, target);
    }
}
