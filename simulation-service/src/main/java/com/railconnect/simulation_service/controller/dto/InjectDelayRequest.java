package com.railconnect.simulation_service.controller.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record InjectDelayRequest(
        @NotNull(message = "Train operation ID is required")
        UUID trainOperationId,
        @Min(value = 1, message = "Delay minutes must be at least 1")
        int delayMinutes,
        String cause,
        String actor
) {}
