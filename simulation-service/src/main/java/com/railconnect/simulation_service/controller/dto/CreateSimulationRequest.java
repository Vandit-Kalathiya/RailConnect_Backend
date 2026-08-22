package com.railconnect.simulation_service.controller.dto;

import com.railconnect.simulation_service.domain.simulation.ClockMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record CreateSimulationRequest(
        @NotBlank(message = "Simulation name is required")
        String name,
        ClockMode clockMode,
        @Positive(message = "Speed factor must be positive")
        Double speedFactor,
        Long seed
) {}
