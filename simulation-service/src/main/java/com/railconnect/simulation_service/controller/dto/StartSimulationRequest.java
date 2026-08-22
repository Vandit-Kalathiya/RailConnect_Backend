package com.railconnect.simulation_service.controller.dto;

import java.time.Instant;

public record StartSimulationRequest(
        Instant startTime,
        Double speedFactor
) {}
