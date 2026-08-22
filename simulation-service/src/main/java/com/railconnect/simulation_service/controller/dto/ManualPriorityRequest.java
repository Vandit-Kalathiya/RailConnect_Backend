package com.railconnect.simulation_service.controller.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ManualPriorityRequest(
        @NotNull(message = "Train operation ID is required")
        UUID trainOperationId,
        @Min(value = 1, message = "Priority must be between 1 and 6")
        @Max(value = 6, message = "Priority must be between 1 and 6")
        int newPriority,
        String reason,
        String actor
) {}
