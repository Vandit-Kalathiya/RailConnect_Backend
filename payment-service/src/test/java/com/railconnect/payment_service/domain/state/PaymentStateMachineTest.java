package com.railconnect.payment_service.domain.state;

import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.exception.InvalidStateTransitionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentStateMachineTest {

    @Test
    @DisplayName("INITIATED can only transition to PENDING")
    void initiatedToPending() {
        PaymentStatus next = PaymentStateMachine.transition(PaymentStatus.INITIATED, PaymentStatus.PENDING);
        assertThat(next).isEqualTo(PaymentStatus.PENDING);

        assertThat(PaymentStateMachine.canTransition(PaymentStatus.INITIATED, PaymentStatus.PENDING)).isTrue();
        assertThat(PaymentStateMachine.canTransition(PaymentStatus.INITIATED, PaymentStatus.CAPTURED)).isFalse();
    }

    @Test
    @DisplayName("PENDING can transition to AUTHORIZED, CAPTURED, FAILED, EXPIRED")
    void pendingTransitions() {
        assertThat(PaymentStateMachine.transition(PaymentStatus.PENDING, PaymentStatus.AUTHORIZED)).isEqualTo(PaymentStatus.AUTHORIZED);
        assertThat(PaymentStateMachine.transition(PaymentStatus.PENDING, PaymentStatus.CAPTURED)).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(PaymentStateMachine.transition(PaymentStatus.PENDING, PaymentStatus.FAILED)).isEqualTo(PaymentStatus.FAILED);
        assertThat(PaymentStateMachine.transition(PaymentStatus.PENDING, PaymentStatus.EXPIRED)).isEqualTo(PaymentStatus.EXPIRED);
    }

    @Test
    @DisplayName("CAPTURED can transition to PARTIALLY_REFUNDED, REFUNDED, DISPUTED")
    void capturedTransitions() {
        assertThat(PaymentStateMachine.transition(PaymentStatus.CAPTURED, PaymentStatus.PARTIALLY_REFUNDED)).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
        assertThat(PaymentStateMachine.transition(PaymentStatus.CAPTURED, PaymentStatus.REFUNDED)).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(PaymentStateMachine.transition(PaymentStatus.CAPTURED, PaymentStatus.DISPUTED)).isEqualTo(PaymentStatus.DISPUTED);
    }

    @Test
    @DisplayName("PARTIALLY_REFUNDED can transition to PARTIALLY_REFUNDED or REFUNDED")
    void partiallyRefundedTransitions() {
        assertThat(PaymentStateMachine.transition(PaymentStatus.PARTIALLY_REFUNDED, PaymentStatus.PARTIALLY_REFUNDED)).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
        assertThat(PaymentStateMachine.transition(PaymentStatus.PARTIALLY_REFUNDED, PaymentStatus.REFUNDED)).isEqualTo(PaymentStatus.REFUNDED);
    }

    @ParameterizedTest
    @EnumSource(value = PaymentStatus.class, names = {"FAILED", "EXPIRED", "REFUNDED", "DISPUTED"})
    @DisplayName("Terminal states cannot transition to any other state")
    void terminalStatesCannotTransition(PaymentStatus terminalState) {
        assertThat(terminalState.isTerminal()).isTrue();

        for (PaymentStatus target : PaymentStatus.values()) {
            assertThat(PaymentStateMachine.canTransition(terminalState, target)).isFalse();
            assertThatThrownBy(() -> PaymentStateMachine.transition(terminalState, target))
                    .isInstanceOf(InvalidStateTransitionException.class);
        }
    }

    @Test
    @DisplayName("Invalid transitions throw InvalidStateTransitionException with details")
    void invalidTransitionThrows() {
        assertThatThrownBy(() -> PaymentStateMachine.transition(PaymentStatus.INITIATED, PaymentStatus.CAPTURED))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("Cannot transition PaymentTransaction from INITIATED to CAPTURED");
    }
}
