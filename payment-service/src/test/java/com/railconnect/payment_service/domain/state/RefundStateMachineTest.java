package com.railconnect.payment_service.domain.state;

import com.railconnect.payment_service.domain.RefundStatus;
import com.railconnect.payment_service.exception.InvalidStateTransitionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RefundStateMachineTest {

    @Test
    @DisplayName("REFUND_REQUESTED transitions to REFUND_PROCESSING or REFUND_FAILED")
    void requestedTransitions() {
        assertThat(RefundStateMachine.transition(RefundStatus.REFUND_REQUESTED, RefundStatus.REFUND_PROCESSING))
                .isEqualTo(RefundStatus.REFUND_PROCESSING);
        assertThat(RefundStateMachine.transition(RefundStatus.REFUND_REQUESTED, RefundStatus.REFUND_FAILED))
                .isEqualTo(RefundStatus.REFUND_FAILED);
    }

    @Test
    @DisplayName("REFUND_PROCESSING transitions to REFUND_COMPLETED or REFUND_FAILED")
    void processingTransitions() {
        assertThat(RefundStateMachine.transition(RefundStatus.REFUND_PROCESSING, RefundStatus.REFUND_COMPLETED))
                .isEqualTo(RefundStatus.REFUND_COMPLETED);
        assertThat(RefundStateMachine.transition(RefundStatus.REFUND_PROCESSING, RefundStatus.REFUND_FAILED))
                .isEqualTo(RefundStatus.REFUND_FAILED);
    }

    @ParameterizedTest
    @EnumSource(value = RefundStatus.class, names = {"REFUND_COMPLETED", "REFUND_FAILED"})
    @DisplayName("Terminal refund states cannot transition")
    void terminalRefundStates(RefundStatus terminal) {
        for (RefundStatus target : RefundStatus.values()) {
            assertThat(RefundStateMachine.canTransition(terminal, target)).isFalse();
            assertThatThrownBy(() -> RefundStateMachine.transition(terminal, target))
                    .isInstanceOf(InvalidStateTransitionException.class);
        }
    }
}
