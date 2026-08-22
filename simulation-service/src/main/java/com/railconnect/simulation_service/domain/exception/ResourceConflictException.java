package com.railconnect.simulation_service.domain.exception;

public class ResourceConflictException extends SimulationDomainException {
    public ResourceConflictException(String message) {
        super(message);
    }

    public ResourceConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
