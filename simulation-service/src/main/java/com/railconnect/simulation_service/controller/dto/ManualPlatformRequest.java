package com.railconnect.simulation_service.controller.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ManualPlatformRequest(
        @NotNull(message = "Train operation ID is required")
        UUID trainOperationId,
        @NotNull(message = "Platform ID is required")
        UUID platformId,
        String reason,
        String actor
) {}
