package com.railconnect.simulation_service.domain.exception;

import com.railconnect.simulation_service.domain.train.TrainLifecycleState;

public class IllegalStateTransitionException extends SimulationDomainException {
    private final TrainLifecycleState currentState;
    private final TrainLifecycleState requestedState;

    public IllegalStateTransitionException(TrainLifecycleState currentState, TrainLifecycleState requestedState) {
        super(String.format("Invalid train lifecycle transition from %s to %s", currentState, requestedState));
        this.currentState = currentState;
        this.requestedState = requestedState;
    }

    public TrainLifecycleState getCurrentState() {
        return currentState;
    }

    public TrainLifecycleState getRequestedState() {
        return requestedState;
    }
}
