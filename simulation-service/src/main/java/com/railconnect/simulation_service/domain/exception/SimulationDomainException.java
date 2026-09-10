package com.railconnect.simulation_service.domain.exception;

import com.railconnect.common.exception.BaseException;

public class SimulationDomainException extends BaseException {
    public SimulationDomainException(String message) {
        super("SIMULATION_ERROR", message);
    }

    public SimulationDomainException(String code, String message) {
        super(code, message);
    }

    public SimulationDomainException(String message, Throwable cause) {
        super("SIMULATION_ERROR", message, cause);
    }
}

