package com.railconnect.simulation_service.domain.train;

import com.railconnect.simulation_service.domain.exception.IllegalStateTransitionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TrainOperationTest {

    private TrainOperation operation;

    @BeforeEach
    void setUp() {
        operation = TrainOperation.builder()
                .id(UUID.randomUUID())
                .trainId("train-12951")
                .trainNumber("12951")
                .journeyDate(LocalDate.of(2026, 9, 19))
                .simulationId(UUID.randomUUID())
                .state(TrainLifecycleState.SCHEDULED)
                .currentPriority(1)
                .build();
    }

    @Test
    @DisplayName("Valid transition updates state correctly")
    void validTransitionUpdatesState() {
        operation.transitionTo(TrainLifecycleState.READY);
        assertEquals(TrainLifecycleState.READY, operation.getState());

        operation.transitionTo(TrainLifecycleState.BOARDING);
        assertEquals(TrainLifecycleState.BOARDING, operation.getState());
    }

    @Test
    @DisplayName("Invalid transition throws IllegalStateTransitionException")
    void invalidTransitionThrowsException() {
        IllegalStateTransitionException exception = assertThrows(
                IllegalStateTransitionException.class,
                () -> operation.transitionTo(TrainLifecycleState.COMPLETED)
        );

        assertEquals(TrainLifecycleState.SCHEDULED, exception.getCurrentState());
        assertEquals(TrainLifecycleState.COMPLETED, exception.getRequestedState());
    }

    @Test
    @DisplayName("Applying delay increments delayMinutes and transitions running train to DELAYED")
    void applyDelayUpdatesMinutesAndState() {
        operation.setState(TrainLifecycleState.RUNNING);
        operation.applyDelay(15);

        assertEquals(15, operation.getDelayMinutes());
        assertEquals(TrainLifecycleState.DELAYED, operation.getState());

        operation.applyDelay(5);
        assertEquals(20, operation.getDelayMinutes());
    }

    @Test
    @DisplayName("Recording departure and arrival transitions lifecycle properly")
    void recordDepartureAndArrival() {
        operation.setState(TrainLifecycleState.BOARDING);
        Instant depTime = Instant.now();
        operation.recordDeparture(depTime);

        assertEquals(depTime, operation.getActualDepartureTime());
        assertEquals(TrainLifecycleState.DEPARTED, operation.getState());

        operation.setState(TrainLifecycleState.APPROACHING_STATION);
        Instant arrTime = Instant.now().plusSeconds(3600);
        operation.recordArrival(arrTime);

        assertEquals(arrTime, operation.getActualArrivalTime());
        assertEquals(TrainLifecycleState.ARRIVED, operation.getState());
    }

    @Test
    @DisplayName("Priority update enforces 1 to 6 boundary")
    void priorityUpdateEnforcesBounds() {
        operation.updatePriority(2);
        assertEquals(2, operation.getCurrentPriority());

        assertThrows(IllegalArgumentException.class, () -> operation.updatePriority(0));
        assertThrows(IllegalArgumentException.class, () -> operation.updatePriority(7));
    }
}
