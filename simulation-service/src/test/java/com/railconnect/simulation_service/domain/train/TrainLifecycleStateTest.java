package com.railconnect.simulation_service.domain.train;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainLifecycleStateTest {

    @Test
    @DisplayName("SCHEDULED state can only transition to READY or CANCELLED")
    void scheduledTransitions() {
        assertTrue(TrainLifecycleState.SCHEDULED.canTransitionTo(TrainLifecycleState.READY));
        assertTrue(TrainLifecycleState.SCHEDULED.canTransitionTo(TrainLifecycleState.CANCELLED));

        assertFalse(TrainLifecycleState.SCHEDULED.canTransitionTo(TrainLifecycleState.RUNNING));
        assertFalse(TrainLifecycleState.SCHEDULED.canTransitionTo(TrainLifecycleState.COMPLETED));
        assertFalse(TrainLifecycleState.SCHEDULED.canTransitionTo(TrainLifecycleState.DEPARTED));
    }

    @Test
    @DisplayName("Full normal lifecycle progression is valid")
    void normalLifecycleProgression() {
        TrainLifecycleState state = TrainLifecycleState.SCHEDULED;

        assertTrue(state.canTransitionTo(TrainLifecycleState.READY));
        state = TrainLifecycleState.READY;

        assertTrue(state.canTransitionTo(TrainLifecycleState.BOARDING));
        state = TrainLifecycleState.BOARDING;

        assertTrue(state.canTransitionTo(TrainLifecycleState.DEPARTED));
        state = TrainLifecycleState.DEPARTED;

        assertTrue(state.canTransitionTo(TrainLifecycleState.RUNNING));
        state = TrainLifecycleState.RUNNING;

        assertTrue(state.canTransitionTo(TrainLifecycleState.APPROACHING_STATION));
        state = TrainLifecycleState.APPROACHING_STATION;

        assertTrue(state.canTransitionTo(TrainLifecycleState.ARRIVED));
        state = TrainLifecycleState.ARRIVED;

        assertTrue(state.canTransitionTo(TrainLifecycleState.DWELLING));
        state = TrainLifecycleState.DWELLING;

        assertTrue(state.canTransitionTo(TrainLifecycleState.DEPARTED));
        state = TrainLifecycleState.DEPARTED;

        assertTrue(state.canTransitionTo(TrainLifecycleState.RUNNING));
        state = TrainLifecycleState.RUNNING;

        assertTrue(state.canTransitionTo(TrainLifecycleState.ARRIVED_DESTINATION));
        state = TrainLifecycleState.ARRIVED_DESTINATION;

        assertTrue(state.canTransitionTo(TrainLifecycleState.COMPLETED));
        state = TrainLifecycleState.COMPLETED;

        assertTrue(state.isTerminal());
    }

    @Test
    @DisplayName("Terminal states have no outgoing transitions")
    void terminalStatesHaveNoOutgoingTransitions() {
        for (TrainLifecycleState next : TrainLifecycleState.values()) {
            assertFalse(TrainLifecycleState.COMPLETED.canTransitionTo(next));
            assertFalse(TrainLifecycleState.CANCELLED.canTransitionTo(next));
            assertFalse(TrainLifecycleState.TERMINATED.canTransitionTo(next));
        }

        assertTrue(TrainLifecycleState.COMPLETED.isTerminal());
        assertTrue(TrainLifecycleState.CANCELLED.isTerminal());
        assertTrue(TrainLifecycleState.TERMINATED.isTerminal());
    }

    @Test
    @DisplayName("Operational deviation states (DELAYED, HELD, SIDELINED) can resume running")
    void operationalDeviationsCanResume() {
        assertTrue(TrainLifecycleState.RUNNING.canTransitionTo(TrainLifecycleState.DELAYED));
        assertTrue(TrainLifecycleState.DELAYED.canTransitionTo(TrainLifecycleState.RUNNING));

        assertTrue(TrainLifecycleState.RUNNING.canTransitionTo(TrainLifecycleState.HELD));
        assertTrue(TrainLifecycleState.HELD.canTransitionTo(TrainLifecycleState.RUNNING));

        assertTrue(TrainLifecycleState.RUNNING.canTransitionTo(TrainLifecycleState.SIDELINED));
        assertTrue(TrainLifecycleState.SIDELINED.canTransitionTo(TrainLifecycleState.RUNNING));

        assertTrue(TrainLifecycleState.RUNNING.canTransitionTo(TrainLifecycleState.DIVERTED));
        assertTrue(TrainLifecycleState.DIVERTED.canTransitionTo(TrainLifecycleState.RUNNING));
    }

    @ParameterizedTest
    @EnumSource(TrainLifecycleState.class)
    @DisplayName("Null transition check always returns false safely")
    void nullTransitionsReturnFalse(TrainLifecycleState state) {
        assertFalse(state.canTransitionTo(null));
    }
}
