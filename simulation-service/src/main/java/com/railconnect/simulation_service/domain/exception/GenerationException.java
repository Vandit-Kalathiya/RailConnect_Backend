package com.railconnect.simulation_service.domain.exception;

public class GenerationException extends SimulationDomainException {
    public GenerationException(String message) {
        super(message);
    }

    public GenerationException(String message, Throwable cause) {
        super(message, cause);
    }
}
