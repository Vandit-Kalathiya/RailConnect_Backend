package com.railconnect.simulation_service.controller.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ManualHoldRequest(
        @NotNull(message = "Train operation ID is required")
        UUID trainOperationId,
        Integer holdDurationSeconds,
        String reason,
        String actor
) {}
