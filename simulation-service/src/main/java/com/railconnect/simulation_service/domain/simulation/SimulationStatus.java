package com.railconnect.simulation_service.domain.simulation;

public enum SimulationStatus {
    CREATED,
    RUNNING,
    PAUSED,
    STOPPED,
    COMPLETED,
    ERROR;

    public boolean isActive() {
        return this == RUNNING || this == PAUSED;
    }
}
