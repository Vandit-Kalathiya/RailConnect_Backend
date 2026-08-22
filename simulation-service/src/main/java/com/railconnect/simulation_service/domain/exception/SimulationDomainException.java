package com.railconnect.simulation_service.domain.exception;

public class SimulationDomainException extends RuntimeException {
    public SimulationDomainException(String message) {
        super(message);
    }

    public SimulationDomainException(String message, Throwable cause) {
        super(message, cause);
    }
}
