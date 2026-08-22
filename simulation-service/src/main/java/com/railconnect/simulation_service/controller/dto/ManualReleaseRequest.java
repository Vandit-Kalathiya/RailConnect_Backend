package com.railconnect.simulation_service.controller.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ManualReleaseRequest(
        @NotNull(message = "Train operation ID is required")
        UUID trainOperationId,
        String reason,
        String actor
) {}
