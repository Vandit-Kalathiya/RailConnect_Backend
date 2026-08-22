package com.railconnect.simulation_service.controller.dto;

import jakarta.validation.constraints.Positive;

public record SetSpeedRequest(
        @Positive(message = "Speed factor must be positive")
        double speedFactor
) {}
