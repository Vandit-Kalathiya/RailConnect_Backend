package com.railconnect.simulation_service.domain.exception;

public class InvalidRouteException extends SimulationDomainException {
    public InvalidRouteException(String message) {
        super(message);
    }

    public InvalidRouteException(String message, Throwable cause) {
        super(message, cause);
    }
}
