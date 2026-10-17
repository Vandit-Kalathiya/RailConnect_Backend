package com.railconnect.payment_service.domain.state;

import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.exception.InvalidStateTransitionException;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Pure, stateless payment state machine.
 *
 * Governs all valid PaymentTransaction state transitions.
 * This is the single authoritative source of truth for what state changes
 * are permitted — not scattered conditionals in service classes.
 *
 * All methods are static. Zero I/O, zero side effects.
 * Exhaustively testable without any Spring context.
 */
public final class PaymentStateMachine {

    private PaymentStateMachine() {}

    /**
     * Allowed transitions: from -> Set<to>
     */
    private static final Map<PaymentStatus, Set<PaymentStatus>> ALLOWED_TRANSITIONS =
        Map.ofEntries(
            Map.entry(PaymentStatus.INITIATED,
                EnumSet.of(PaymentStatus.PENDING)),

            Map.entry(PaymentStatus.PENDING,
                EnumSet.of(
                    PaymentStatus.AUTHORIZED,
                    PaymentStatus.CAPTURED,   // UPI/wallets bypass AUTHORIZED
                    PaymentStatus.FAILED,
                    PaymentStatus.EXPIRED)),

            Map.entry(PaymentStatus.AUTHORIZED,
                EnumSet.of(
                    PaymentStatus.CAPTURED,
                    PaymentStatus.FAILED)),

            Map.entry(PaymentStatus.CAPTURED,
                EnumSet.of(
                    PaymentStatus.PARTIALLY_REFUNDED,
                    PaymentStatus.REFUNDED,
                    PaymentStatus.DISPUTED)),

            Map.entry(PaymentStatus.PARTIALLY_REFUNDED,
                EnumSet.of(
                    PaymentStatus.PARTIALLY_REFUNDED, // Additional partial refunds
                    PaymentStatus.REFUNDED,
                    PaymentStatus.DISPUTED)),

            // Terminal states — no outgoing transitions
            Map.entry(PaymentStatus.REFUNDED,        Collections.emptySet()),
            Map.entry(PaymentStatus.FAILED,          Collections.emptySet()),
            Map.entry(PaymentStatus.EXPIRED,         Collections.emptySet()),
            Map.entry(PaymentStatus.DISPUTED,        Collections.emptySet())
        );

    /**
     * Validates and returns the target status if the transition is permitted.
     *
     * @param current   current status of the transaction
     * @param target    desired target status
     * @param context   human-readable context for anomaly logging (e.g. "webhook:payment.captured")
     * @return target status (same reference) if valid
     * @throws InvalidStateTransitionException if the transition is not permitted
     */
    public static PaymentStatus transition(PaymentStatus current, PaymentStatus target) {
        return transition(current, target, "DEFAULT");
    }

    public static PaymentStatus transition(PaymentStatus current,
                                           PaymentStatus target,
                                           String context) {
        Set<PaymentStatus> allowed = ALLOWED_TRANSITIONS.getOrDefault(current, Collections.emptySet());
        if (!allowed.contains(target)) {
            throw new InvalidStateTransitionException(
                "PAYMENT_INVALID_TRANSITION",
                String.format(
                    "Cannot transition PaymentTransaction from %s to %s [context=%s]",
                    current, target, context)
            );
        }
        return target;
    }

    /**
     * Returns true if the given transition is valid without throwing.
     * Useful for out-of-order webhook detection before deciding to anomaly-log.
     */
    public static boolean isValidTransition(PaymentStatus current, PaymentStatus target) {
        return ALLOWED_TRANSITIONS.getOrDefault(current, Collections.emptySet()).contains(target);
    }

    public static boolean canTransition(PaymentStatus current, PaymentStatus target) {
        return isValidTransition(current, target);
    }

    /**
     * Returns all statuses that can legally transition to the given target.
     * Useful for reconciliation queries.
     */
    public static Set<PaymentStatus> getAllowedTargets(PaymentStatus current) {
        return Collections.unmodifiableSet(
            ALLOWED_TRANSITIONS.getOrDefault(current, Collections.emptySet())
        );
    }
}
